package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRPushDescriptor.*;
import static org.lwjgl.vulkan.VK13.*;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.shaderc.Shaderc;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkComputePipelineCreateInfo;
import org.lwjgl.vulkan.VkDescriptorBufferInfo;
import org.lwjgl.vulkan.VkDescriptorImageInfo;
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding;
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryBarrier;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkPushConstantRange;
import org.lwjgl.vulkan.VkSamplerCreateInfo;
import org.lwjgl.vulkan.VkShaderModuleCreateInfo;
import org.lwjgl.vulkan.VkWriteDescriptorSet;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * Turns the game's finished picture into the encoder's input: scaled to the output size and converted to YUV by a
 * compute shader, straight from the image the game drew. The encoder's pictures cannot be written by shaders, so the
 * shader fills a buffer that is then copied into them. Everything is recorded into the game's own command buffer.
 */
@Lwjgl3Aware
final class FrameConverter {

    private static final String SHADER = "#version 450\n" + "layout(local_size_x = 8, local_size_y = 8) in;\n"
        + "layout(binding = 0) uniform sampler2D src;\n"
        + "layout(std430, binding = 1) writeonly buffer Out { uint o[]; };\n"
        + "layout(push_constant) uniform P {\n"
        // Where the game's picture lies in the output, in output pixels (x, y, w, h).
        + "  vec4 rect; ivec2 coded; ivec2 size; int flip; int yuv444; int full; int bt601; int taps; int nearest;\n"
        // Colour correction: a curve, then a matrix with an offset in w. No curve (0) means none of it.
        + "  float curve; float unused; vec4 red; vec4 green; vec4 blue; };\n"
        + "vec3 grade(vec3 c) {\n"
        + "  if (curve == 0) return c;\n"
        + "  vec4 p = vec4(pow(c, vec3(curve)), 1);\n"
        + "  return clamp(vec3(dot(red, p), dot(green, p), dot(blue, p)), 0.0, 1.0);\n"
        + "}\n"
        + "vec3 rgb(ivec2 p) {\n"
        + "  vec2 at = (vec2(min(p, size - 1)) - rect.xy) / rect.zw;\n"
        + "  vec2 px = 1.0 / rect.zw;\n"
        + "  vec2 mid = at + 0.5 * px;\n"
        + "  if (any(lessThan(mid, vec2(0))) || any(greaterThan(mid, vec2(1)))) return vec3(0);\n"
        + "  ivec2 ts = textureSize(src, 0);\n"
        + "  if (nearest != 0) {\n"
        + "    if (flip != 0) mid.y = 1.0 - mid.y;\n"
        + "    return grade(texelFetch(src, clamp(ivec2(mid * ts), ivec2(0), ts - 1), 0).rgb);\n"
        + "  }\n"
        + "  vec3 c = vec3(0);\n"
        + "  for (int y = 0; y < taps; y++) for (int x = 0; x < taps; x++) {\n"
        + "    vec2 t = at + px * (vec2(x, y) + 0.5) / taps;\n"
        + "    if (flip != 0) t.y = 1.0 - t.y;\n"
        + "    c += textureLod(src, t, 0).rgb;\n"
        + "  }\n"
        + "  return grade(c / float(taps * taps));\n"
        + "}\n"
        + "float luma(vec3 c) { return dot(c, bt601 != 0 ? vec3(0.299, 0.587, 0.114) : vec3(0.2126, 0.7152, 0.0722)); }\n"
        + "uint y8(vec3 c) { float y = luma(c); return uint((full != 0 ? y * 255.0 : 16.0 + y * 219.0) + 0.5); }\n"
        + "uint uv8(vec3 c) {\n"
        + "  float y = luma(c);\n"
        + "  vec2 uv = (c.br - y) / (bt601 != 0 ? vec2(1.772, 1.402) : vec2(1.8556, 1.5748));\n"
        + "  uvec2 i = uvec2(clamp(uv * (full != 0 ? 255.0 : 224.0) + 128.0, 0.0, 255.0) + 0.5);\n"
        + "  return min(i.x, 255u) | min(i.y, 255u) << 8;\n"
        + "}\n"
        + "void main() {\n"
        // One invocation makes a block of 4x2 pixels.
        + "  ivec2 b = ivec2(gl_GlobalInvocationID.xy) * ivec2(4, 2);\n"
        + "  if (b.x >= coded.x || b.y >= coded.y) return;\n"
        + "  vec3 c[8];\n"
        + "  for (int i = 0; i < 8; i++) c[i] = rgb(b + ivec2(i & 3, i >> 2));\n"
        + "  int chroma = coded.x * coded.y / 4;\n"
        + "  for (int r = 0; r < 2; r++) {\n"
        + "    int k = r * 4;\n"
        + "    o[((b.y + r) * coded.x + b.x) / 4] = y8(c[k]) | y8(c[k + 1]) << 8 | y8(c[k + 2]) << 16 | y8(c[k + 3]) << 24;\n"
        + "    if (yuv444 != 0) {\n"
        + "      int at = chroma + ((b.y + r) * coded.x + b.x) / 2;\n"
        + "      o[at] = uv8(c[k]) | uv8(c[k + 1]) << 16;\n"
        + "      o[at + 1] = uv8(c[k + 2]) | uv8(c[k + 3]) << 16;\n"
        + "    }\n"
        + "  }\n"
        + "  if (yuv444 == 0) o[chroma + (b.y / 2 * coded.x + b.x) / 4] =\n"
        + "    uv8((c[0] + c[1] + c[4] + c[5]) * 0.25) | uv8((c[2] + c[3] + c[6] + c[7]) * 0.25) << 16;\n"
        + "}\n";
    private static final int PUSH = 112;

    /**
     * The same for the usual case, a picture that keeps its size: every pixel is read as it is, with nothing decided
     * per pixel. What the settings decide is put in front of it (see {@link #fastShader}).
     */
    private static final String FAST = "layout(local_size_x = 8, local_size_y = 8) in;\n"
        + "layout(binding = 0) uniform sampler2D src;\n"
        + "layout(std430, binding = 1) writeonly buffer Out { uint o[]; };\n"
        + "layout(push_constant) uniform P {\n"
        + "  vec4 rect; ivec2 coded; ivec2 size; int flip; int yuv444; int full; int bt601; int taps; int nearest;\n"
        + "  float curve; float unused; vec4 red; vec4 green; vec4 blue; };\n"
        + "vec3 at(ivec2 p) {\n"
        + "  vec3 c = texelFetch(src, min(p, size - 1), 0).rgb;\n"
        + "  if (!GRADE) return c;\n"
        + "  vec4 q = vec4(pow(c, vec3(curve)), 1);\n"
        + "  return clamp(vec3(dot(red, q), dot(green, q), dot(blue, q)), 0.0, 1.0);\n"
        + "}\n"
        + "vec2 uv(vec3 c) { return (c.br - dot(c, K)) * UV; }\n"
        + "void main() {\n"
        + "  ivec2 b = ivec2(gl_GlobalInvocationID.xy) * ivec2(4, 2);\n"
        + "  if (b.x >= coded.x || b.y >= coded.y) return;\n"
        + "  vec3 a0 = at(b), a1 = at(b + ivec2(1, 0)), a2 = at(b + ivec2(2, 0)), a3 = at(b + ivec2(3, 0));\n"
        + "  vec3 b0 = at(b + ivec2(0, 1)), b1 = at(b + ivec2(1, 1)), b2 = at(b + ivec2(2, 1)), b3 = at(b + ivec2(3, 1));\n"
        + "  int line = coded.x / 4, i = b.y * line + b.x / 4;\n"
        + "  o[i] = packUnorm4x8(vec4(dot(a0, K), dot(a1, K), dot(a2, K), dot(a3, K)) * Y + Y0);\n"
        + "  o[i + line] = packUnorm4x8(vec4(dot(b0, K), dot(b1, K), dot(b2, K), dot(b3, K)) * Y + Y0);\n"
        + "  o[coded.x * coded.y / 4 + b.y / 2 * line + b.x / 4] = packUnorm4x8(\n"
        + "    vec4(uv((a0 + a1 + b0 + b1) * 0.25), uv((a2 + a3 + b2 + b3) * 0.25)) + 128.0 / 255.0);\n"
        + "}\n";

    /** What the settings decide, as constants, and {@link #FAST}. */
    static String fastShader(VideoEncoder.Config c, boolean graded) {
        String chroma = c.fullRange ? "1.0" : "(224.0 / 255.0)";
        return "#version 450\n" + "const bool GRADE = "
            + graded
            + ";\n"
            + (c.bt601 ? "const vec3 K = vec3(0.299, 0.587, 0.114);\nconst vec2 UV = " + chroma + " / vec2(1.772, 1.402);\n"
                : "const vec3 K = vec3(0.2126, 0.7152, 0.0722);\nconst vec2 UV = " + chroma + " / vec2(1.8556, 1.5748);\n")
            + (c.fullRange ? "const float Y = 1.0, Y0 = 0.0;\n" : "const float Y = 219.0 / 255.0, Y0 = 16.0 / 255.0;\n")
            + FAST;
    }

    /** CLIENTM_ME_FAST=0 always takes the general shader. */
    private static final boolean FAST_OFF = "0".equals(System.getenv("CLIENTM_ME_FAST"));

    private final VkDevice device;
    private final PictureEncoder encoder;
    private final VideoEncoder.Config config;
    private final int canvasWidth, canvasHeight;
    /** 0: smooth, 1: area (best when shrinking), 2: sharp pixels. */
    private final int filter;
    private final float[] grade;
    private long setLayout, layout, pipeline, fast, sampler;
    /** One for the game's queue and one for the queue beside it, which may both be converting. */
    private final long[] buffers = new long[2], memories = new long[2];
    private final long bufferSize;

    /** @param canvasWidth the shape the game's picture is fitted into; 0 for the picture's own */
    FrameConverter(VkPhysicalDevice gpu, VkDevice device, PictureEncoder encoder, VideoEncoder.Config config,
        int canvasWidth, int canvasHeight, int filter) {
        this.device = device;
        this.encoder = encoder;
        this.config = config;
        this.canvasWidth = canvasWidth;
        this.canvasHeight = canvasHeight;
        this.filter = filter;
        grade = grade(config);
        long pixels = (long) encoder.codedWidth() * encoder.codedHeight();
        bufferSize = config.yuv444 ? pixels * 3 : pixels * 3 / 2;
        boolean done = false;
        try {
            create(gpu);
            done = true;
        } finally {
            if (!done) destroy();
        }
    }

    private void create(VkPhysicalDevice gpu) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            VkDescriptorSetLayoutBinding.Buffer bindings = VkDescriptorSetLayoutBinding.calloc(2, stack);
            bindings.get(0)
                .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .descriptorCount(1)
                .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            bindings.get(1)
                .binding(1)
                .descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                .descriptorCount(1)
                .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT);
            check(
                vkCreateDescriptorSetLayout(
                    device,
                    VkDescriptorSetLayoutCreateInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_DESCRIPTOR_SET_LAYOUT_CREATE_PUSH_DESCRIPTOR_BIT_KHR)
                        .pBindings(bindings),
                    null,
                    p));
            setLayout = p.get(0);
            VkPushConstantRange.Buffer push = VkPushConstantRange.calloc(1, stack);
            push.get(0)
                .stageFlags(VK_SHADER_STAGE_COMPUTE_BIT)
                .size(PUSH);
            check(
                vkCreatePipelineLayout(
                    device,
                    VkPipelineLayoutCreateInfo.calloc(stack)
                        .sType$Default()
                        .setLayoutCount(1)
                        .pSetLayouts(stack.longs(setLayout))
                        .pPushConstantRanges(push),
                    null,
                    p));
            layout = p.get(0);
            pipeline = pipeline(stack, SHADER);
            if (!FAST_OFF && !config.yuv444) fast = pipeline(stack, fastShader(config, grade[0] != 0));
            check(
                vkCreateSampler(
                    device,
                    VkSamplerCreateInfo.calloc(stack)
                        .sType$Default()
                        .magFilter(VK_FILTER_LINEAR)
                        .minFilter(VK_FILTER_LINEAR)
                        .addressModeU(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                        .addressModeV(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE)
                        .addressModeW(VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE),
                    null,
                    p));
            sampler = p.get(0);
            for (int i = 0; i < buffers.length; i++) createBuffer(gpu, stack, i);
        }
    }

    private void createBuffer(VkPhysicalDevice gpu, MemoryStack stack, int index) {
        LongBuffer p = stack.mallocLong(1);
        check(
            vkCreateBuffer(
                device,
                VkBufferCreateInfo.calloc(stack)
                    .sType$Default()
                    .size(bufferSize)
                    .usage(VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_SRC_BIT),
                null,
                p));
        buffers[index] = p.get(0);
        VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
        vkGetBufferMemoryRequirements(device, buffers[index], needs);
        VkPhysicalDeviceMemoryProperties types = VkPhysicalDeviceMemoryProperties.calloc(stack);
        vkGetPhysicalDeviceMemoryProperties(gpu, types);
        int type = 0;
        while (type < types.memoryTypeCount()
            && ((needs.memoryTypeBits() & 1 << type) == 0 || (types.memoryTypes(type)
                .propertyFlags() & VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT) == 0))
            type++;
        check(
            vkAllocateMemory(
                device,
                VkMemoryAllocateInfo.calloc(stack)
                    .sType$Default()
                    .allocationSize(needs.size())
                    .memoryTypeIndex(type),
                null,
                p));
        memories[index] = p.get(0);
        check(vkBindBufferMemory(device, buffers[index], memories[index], 0));
    }

    private long pipeline(MemoryStack stack, String shader) {
        LongBuffer p = stack.mallocLong(1);
        long module = compile(stack, shader);
        VkComputePipelineCreateInfo.Buffer info = VkComputePipelineCreateInfo.calloc(1, stack);
        info.get(0)
            .sType$Default()
            .layout(layout)
            .stage()
            .sType$Default()
            .stage(VK_SHADER_STAGE_COMPUTE_BIT)
            .module(module)
            .pName(stack.UTF8("main"));
        int made = vkCreateComputePipelines(device, VK_NULL_HANDLE, info, null, p);
        vkDestroyShaderModule(device, module, null);
        check(made);
        return p.get(0);
    }

    private long compile(MemoryStack stack, String shader) {
        long compiler = Shaderc.shaderc_compiler_initialize();
        long options = Shaderc.shaderc_compile_options_initialize();
        Shaderc.shaderc_compile_options_set_optimization_level(options, Shaderc.shaderc_optimization_level_performance);
        Shaderc.shaderc_compile_options_set_target_env(
            options,
            Shaderc.shaderc_target_env_vulkan,
            Shaderc.shaderc_env_version_vulkan_1_3);
        long result = Shaderc.shaderc_compile_into_spv(
            compiler,
            shader,
            Shaderc.shaderc_compute_shader,
            "meclipse.comp",
            "main",
            options);
        try {
            if (Shaderc.shaderc_result_get_compilation_status(result) != Shaderc.shaderc_compilation_status_success)
                throw new IllegalStateException(Shaderc.shaderc_result_get_error_message(result));
            ByteBuffer code = Shaderc.shaderc_result_get_bytes(result);
            LongBuffer p = stack.mallocLong(1);
            check(
                vkCreateShaderModule(
                    device,
                    VkShaderModuleCreateInfo.calloc(stack)
                        .sType$Default()
                        .pCode(code),
                    null,
                    p));
            return p.get(0);
        } finally {
            Shaderc.shaderc_result_release(result);
            Shaderc.shaderc_compile_options_release(options);
            Shaderc.shaderc_compiler_release(compiler);
        }
    }

    /**
     * Records the conversion into an input picture of the encoder.
     *
     * @param view    the game's picture, in GENERAL layout
     * @param topDown false when its first row is the bottom one, as in OpenGL
     * @param aside   whether the commands go to the queue beside the game's
     */
    void record(VkCommandBuffer cmd, long view, int width, int height, boolean topDown, int input, boolean aside) {
        long buffer = buffers[aside ? 1 : 0];
        boolean same = fast != 0 && topDown
            && width == config.width
            && height == config.height
            && (canvasWidth == 0 || canvasWidth == width)
            && (canvasHeight == 0 || canvasHeight == height);
        try (MemoryStack stack = stackPush()) {
            barrier(
                stack,
                cmd,
                VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                VK_ACCESS_MEMORY_WRITE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT);
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, same ? fast : pipeline);
            VkWriteDescriptorSet.Buffer writes = VkWriteDescriptorSet.calloc(2, stack);
            VkDescriptorImageInfo.Buffer image = VkDescriptorImageInfo.calloc(1, stack);
            image.get(0)
                .sampler(sampler)
                .imageView(view)
                .imageLayout(VK_IMAGE_LAYOUT_GENERAL);
            VkDescriptorBufferInfo.Buffer storage = VkDescriptorBufferInfo.calloc(1, stack);
            storage.get(0)
                .buffer(buffer)
                .range(bufferSize);
            writes.get(0)
                .sType$Default()
                .descriptorType(VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .descriptorCount(1)
                .pImageInfo(image);
            writes.get(1)
                .sType$Default()
                .dstBinding(1)
                .descriptorType(VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                .descriptorCount(1)
                .pBufferInfo(storage);
            vkCmdPushDescriptorSetKHR(cmd, VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, writes);
            vkCmdPushConstants(cmd, layout, VK_SHADER_STAGE_COMPUTE_BIT, 0, constants(stack, width, height, topDown));
            vkCmdDispatch(cmd, (encoder.codedWidth() / 4 + 7) / 8, (encoder.codedHeight() / 2 + 7) / 8, 1);
            barrier(
                stack,
                cmd,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_ACCESS_SHADER_WRITE_BIT,
                VK_PIPELINE_STAGE_TRANSFER_BIT,
                VK_ACCESS_TRANSFER_READ_BIT);

            encoder.fill(stack, cmd, buffer, input);
        }
    }

    private ByteBuffer constants(MemoryStack stack, int width, int height, boolean topDown) {
        VideoEncoder.Config c = config;
        // The game's picture is fitted into the canvas, the canvas into the output; what is left over stays black.
        float cw = canvasWidth > 0 ? canvasWidth : width, ch = canvasHeight > 0 ? canvasHeight : height;
        float toOutput = Math.min(c.width / cw, c.height / ch);
        float scale = Math.min(cw / width, ch / height) * toOutput;
        float w = width * scale, h = height * scale;
        int taps = filter == 1 ? Math.max(1, Math.min(4, (int) Math.ceil(1 / scale - 0.01f))) : 1;
        ByteBuffer b = stack.calloc(PUSH);
        b.putFloat(Math.round((c.width - w) / 2))
            .putFloat(Math.round((c.height - h) / 2))
            .putFloat(w)
            .putFloat(h)
            .putInt(encoder.codedWidth())
            .putInt(encoder.codedHeight())
            .putInt(c.width)
            .putInt(c.height)
            .putInt(topDown ? 0 : 1)
            .putInt(c.yuv444 ? 1 : 0)
            .putInt(c.fullRange ? 1 : 0)
            .putInt(c.bt601 ? 1 : 0)
            .putInt(taps)
            .putInt(filter == 2 ? 1 : 0);
        for (float f : grade) b.putFloat(f);
        b.flip();
        return b;
    }

    /** OBS's colour correction: the curve, a gap, then the rows for red, green and blue. All 0 when it is not used. */
    static float[] grade(VideoEncoder.Config c) {
        float[] all = new float[14];
        if (c.gamma == 0 && c.contrast == 0 && c.brightness == 0 && c.saturation == 0 && c.hue == 0) return all;
        double gamma = c.gamma / 100.0, contrast = c.contrast / 100.0, saturation = 1 + c.saturation / 100.0;
        all[0] = (float) (gamma < 0 ? 1 - gamma : 1 / (1 + gamma));
        contrast = contrast < 0 ? 1 / (1 - contrast) : 1 + contrast;
        double cos = Math.cos(Math.toRadians(c.hue)), sin = Math.sin(Math.toRadians(c.hue)) / Math.sqrt(3);
        double third = (1 - cos) / 3;
        double[][] hue = { { cos + third, third - sin, third + sin }, { third + sin, cos + third, third - sin },
            { third - sin, third + sin, cos + third } };
        double[] grey = { 0.299, 0.587, 0.114 };
        for (int row = 0; row < 3; row++) {
            for (int from = 0; from < 3; from++) {
                // First the saturation, then the hue; both keep greys as they are.
                double v = 0;
                for (int k = 0; k < 3; k++)
                    v += hue[row][k] * ((k == from ? saturation : 0) + (1 - saturation) * grey[from]);
                all[2 + row * 4 + from] = (float) (v * contrast);
            }
            all[2 + row * 4 + 3] = (float) ((1 - contrast) / 2 + c.brightness / 100.0);
        }
        return all;
    }

    private static void barrier(MemoryStack stack, VkCommandBuffer cmd, int fromStage, int fromAccess, int toStage,
        int toAccess) {
        VkMemoryBarrier.Buffer b = VkMemoryBarrier.calloc(1, stack);
        b.get(0)
            .sType$Default()
            .srcAccessMask(fromAccess)
            .dstAccessMask(toAccess);
        vkCmdPipelineBarrier(cmd, fromStage, toStage, 0, b, null, null);
    }

    void destroy() {
        vkDestroyPipeline(device, pipeline, null);
        vkDestroyPipeline(device, fast, null);
        vkDestroyPipelineLayout(device, layout, null);
        vkDestroyDescriptorSetLayout(device, setLayout, null);
        vkDestroySampler(device, sampler, null);
        for (int i = 0; i < buffers.length; i++) {
            vkDestroyBuffer(device, buffers[i], null);
            vkFreeMemory(device, memories[i], null);
        }
    }

    private static void check(int result) {
        if (result != VK_SUCCESS)
            throw new IllegalStateException("Could not set up the picture conversion (Vulkan error " + result + ")");
    }
}
