package com.clientm.vulkan.meclipse;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRVideoEncodeH264.*;
import static org.lwjgl.vulkan.KHRVideoEncodeQueue.*;
import static org.lwjgl.vulkan.KHRVideoQueue.*;
import static org.lwjgl.vulkan.VK13.*;
import static org.lwjgl.vulkan.video.STDVulkanVideoCodecH264.*;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VkBindVideoSessionMemoryInfoKHR;
import org.lwjgl.vulkan.VkBufferCreateInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDependencyInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkImageCreateInfo;
import org.lwjgl.vulkan.VkImageMemoryBarrier2;
import org.lwjgl.vulkan.VkImageViewCreateInfo;
import org.lwjgl.vulkan.VkMemoryAllocateInfo;
import org.lwjgl.vulkan.VkMemoryRequirements;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkQueryPoolCreateInfo;
import org.lwjgl.vulkan.VkQueryPoolVideoEncodeFeedbackCreateInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkQueueFamilyProperties2;
import org.lwjgl.vulkan.VkQueueFamilyVideoPropertiesKHR;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.lwjgl.vulkan.VkTimelineSemaphoreSubmitInfo;
import org.lwjgl.vulkan.VkVideoBeginCodingInfoKHR;
import org.lwjgl.vulkan.VkVideoCapabilitiesKHR;
import org.lwjgl.vulkan.VkVideoCodingControlInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeCapabilitiesKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264CapabilitiesKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264DpbSlotInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264NaluSliceInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264PictureInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264ProfileInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264RateControlInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264RateControlLayerInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264SessionParametersAddInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264SessionParametersCreateInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH264SessionParametersGetInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeQualityLevelInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeRateControlInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeRateControlLayerInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeSessionParametersGetInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeUsageInfoKHR;
import org.lwjgl.vulkan.VkVideoEndCodingInfoKHR;
import org.lwjgl.vulkan.VkVideoPictureResourceInfoKHR;
import org.lwjgl.vulkan.VkVideoProfileInfoKHR;
import org.lwjgl.vulkan.VkVideoProfileListInfoKHR;
import org.lwjgl.vulkan.VkVideoReferenceSlotInfoKHR;
import org.lwjgl.vulkan.VkVideoSessionCreateInfoKHR;
import org.lwjgl.vulkan.VkVideoSessionMemoryRequirementsKHR;
import org.lwjgl.vulkan.VkVideoSessionParametersCreateInfoKHR;
import org.lwjgl.vulkan.video.StdVideoEncodeH264PictureInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264ReferenceInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264ReferenceListsInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264SliceHeader;
import org.lwjgl.vulkan.video.StdVideoH264PictureParameterSet;
import org.lwjgl.vulkan.video.StdVideoH264SequenceParameterSet;
import org.lwjgl.vulkan.video.StdVideoH264SequenceParameterSetVui;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * H.264 encoding on the graphics card's video encoder, straight from Vulkan images (VK_KHR_video_encode_h264). No
 * B-frames and one reference, the fastest arrangement. Not thread safe: one thread submits and collects.
 */
@Lwjgl3Aware
public final class VideoEncoder {

    /** The extensions the device has to be created with. */
    public static final String[] EXTENSIONS = { VK_KHR_VIDEO_QUEUE_EXTENSION_NAME,
        VK_KHR_VIDEO_ENCODE_QUEUE_EXTENSION_NAME, VK_KHR_VIDEO_ENCODE_H264_EXTENSION_NAME };

    public enum Rate {
        CQP,
        CBR,
        VBR
    }

    @Lwjgl3Aware
    public static final class Config {

        public int width, height, fps = 60;
        public Rate rate = Rate.CQP;
        public int qp = 20;
        public long bitrate = 50_000_000;
        /** Baseline (CAVLC) is the fast one; High (CABAC, 8x8 blocks) makes smaller files. */
        public boolean high;
        /** Full colour resolution; always uses the High 4:4:4 profile. */
        public boolean yuv444;
        public boolean fullRange;
        public boolean bt601;
        public int keyframeEvery = 250;
        /** 0 is the fastest; the driver says how many there are. */
        public int qualityLevel;
        public int inputs = 8, slots = 8;
    }

    /** One finished picture. The data is only valid until the next call to the encoder. */
    @Lwjgl3Aware
    public static final class Packet {

        public ByteBuffer data;
        public boolean key;
        public long tag;
    }

    @Lwjgl3Aware
    private static final class Slot {

        VkCommandBuffer cmd;
        long fence, buffer, memory, tag;
        ByteBuffer mapped;
        boolean key;
    }

    public final Config config;
    public final int codedWidth, codedHeight;
    public final int format;
    /** Input pictures (NV12, or its 4:4:4 version), usable on every queue family given to the constructor. */
    public final long[] inputImages;
    private final long[] inputMemory, inputViews;
    /** SPS and PPS with start codes. */
    public final byte[] header;

    private final VkPhysicalDevice gpu;
    private final VkDevice device;
    private final VkQueue queue;
    private final VkPhysicalDeviceMemoryProperties memoryTypes = VkPhysicalDeviceMemoryProperties.calloc();
    private final int[] families;
    private long session, parameters, pool, queries;
    private long[] sessionMemory;
    private long dpbImage, dpbMemory;
    private final long[] dpbViews = new long[2];
    private final ArrayDeque<Integer> free = new ArrayDeque<>(), busy = new ArrayDeque<>();
    private final Slot[] slots;
    private int returned = -1;
    private final int bufferSize;
    private boolean started;
    private int sinceKey, idrId;
    private boolean forceKey;
    private final Packet packet = new Packet();

    /** The queue family that can encode H.264, or -1. */
    public static int encodeFamily(VkPhysicalDevice gpu) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer n = stack.mallocInt(1);
            vkEnumerateDeviceExtensionProperties(gpu, (String) null, n, null);
            VkExtensionProperties.Buffer found = VkExtensionProperties.malloc(n.get(0));
            try {
                vkEnumerateDeviceExtensionProperties(gpu, (String) null, n, found);
                for (String wanted : EXTENSIONS) {
                    boolean has = false;
                    for (int i = 0; i < n.get(0) && !has; i++) has = wanted.equals(
                        found.get(i)
                            .extensionNameString());
                    if (!has) return -1;
                }
            } finally {
                found.free();
            }
            vkGetPhysicalDeviceQueueFamilyProperties2(gpu, n, null);
            VkQueueFamilyProperties2.Buffer props = VkQueueFamilyProperties2.calloc(n.get(0), stack);
            VkQueueFamilyVideoPropertiesKHR.Buffer video = VkQueueFamilyVideoPropertiesKHR.calloc(n.get(0), stack);
            for (int i = 0; i < n.get(0); i++) {
                video.get(i)
                    .sType$Default();
                props.get(i)
                    .sType$Default()
                    .pNext(
                        video.get(i)
                            .address());
            }
            vkGetPhysicalDeviceQueueFamilyProperties2(gpu, n, props);
            for (int i = 0; i < n.get(0); i++) if ((video.get(i)
                .videoCodecOperations() & VK_VIDEO_CODEC_OPERATION_ENCODE_H264_BIT_KHR) != 0) return i;
            return -1;
        }
    }

    /**
     * @param writers every queue family that writes the input pictures; the encoder's own is added
     */
    public VideoEncoder(VkPhysicalDevice gpu, VkDevice device, int encodeFamily, int[] writers, Config config) {
        this.gpu = gpu;
        this.device = device;
        this.config = config;
        this.families = withFamily(writers, encodeFamily);
        codedWidth = (config.width + 15) & ~15;
        codedHeight = (config.height + 15) & ~15;
        format = config.yuv444 ? VK_FORMAT_G8_B8R8_2PLANE_444_UNORM : VK_FORMAT_G8_B8R8_2PLANE_420_UNORM;
        bufferSize = Math.max(1 << 20, codedWidth * codedHeight * (config.yuv444 ? 3 : 2));
        inputImages = new long[config.inputs];
        inputMemory = new long[config.inputs];
        inputViews = new long[config.inputs];
        slots = new Slot[config.slots];
        vkGetPhysicalDeviceMemoryProperties(gpu, memoryTypes);
        boolean done = false;
        try (MemoryStack stack = stackPush()) {
            PointerBuffer q = stack.mallocPointer(1);
            vkGetDeviceQueue(device, encodeFamily, 0, q);
            queue = new VkQueue(q.get(0), device);
            createSession(stack, encodeFamily);
            header = createParameters(stack);
            createPictures(stack);
            createSlots(stack, encodeFamily);
            done = true;
        } finally {
            if (!done) destroy();
        }
    }

    private static int[] withFamily(int[] all, int extra) {
        java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
        for (int f : all) set.add(f);
        set.add(extra);
        int[] out = new int[set.size()];
        int i = 0;
        for (int f : set) out[i++] = f;
        return out;
    }

    private int profileIdc() {
        return config.yuv444 ? STD_VIDEO_H264_PROFILE_IDC_HIGH_444_PREDICTIVE
            : config.high ? STD_VIDEO_H264_PROFILE_IDC_HIGH : STD_VIDEO_H264_PROFILE_IDC_BASELINE;
    }

    private VkVideoProfileInfoKHR profile(MemoryStack stack) {
        VkVideoEncodeUsageInfoKHR usage = VkVideoEncodeUsageInfoKHR.calloc(stack)
            .sType$Default()
            .videoUsageHints(VK_VIDEO_ENCODE_USAGE_RECORDING_BIT_KHR)
            .videoContentHints(VK_VIDEO_ENCODE_CONTENT_RENDERED_BIT_KHR)
            .tuningMode(VK_VIDEO_ENCODE_TUNING_MODE_LOW_LATENCY_KHR);
        VkVideoEncodeH264ProfileInfoKHR h264 = VkVideoEncodeH264ProfileInfoKHR.calloc(stack)
            .sType$Default()
            .stdProfileIdc(profileIdc())
            .pNext(usage.address());
        return VkVideoProfileInfoKHR.calloc(stack)
            .sType$Default()
            .pNext(h264.address())
            .videoCodecOperation(VK_VIDEO_CODEC_OPERATION_ENCODE_H264_BIT_KHR)
            .chromaSubsampling(
                config.yuv444 ? VK_VIDEO_CHROMA_SUBSAMPLING_444_BIT_KHR : VK_VIDEO_CHROMA_SUBSAMPLING_420_BIT_KHR)
            .lumaBitDepth(VK_VIDEO_COMPONENT_BIT_DEPTH_8_BIT_KHR)
            .chromaBitDepth(VK_VIDEO_COMPONENT_BIT_DEPTH_8_BIT_KHR);
    }

    private VkVideoProfileListInfoKHR profileList(MemoryStack stack) {
        return VkVideoProfileListInfoKHR.calloc(stack)
            .sType$Default()
            .pProfiles(VkVideoProfileInfoKHR.create(profile(stack).address(), 1));
    }

    private void createSession(MemoryStack stack, int family) {
        VkVideoEncodeH264CapabilitiesKHR h264 = VkVideoEncodeH264CapabilitiesKHR.calloc(stack)
            .sType$Default();
        VkVideoEncodeCapabilitiesKHR encode = VkVideoEncodeCapabilitiesKHR.calloc(stack)
            .sType$Default()
            .pNext(h264.address());
        VkVideoCapabilitiesKHR caps = VkVideoCapabilitiesKHR.calloc(stack)
            .sType$Default()
            .pNext(encode.address());
        check(vkGetPhysicalDeviceVideoCapabilitiesKHR(gpu, profile(stack), caps), "read the encoder's limits");
        if (codedWidth > caps.maxCodedExtent()
            .width() || codedHeight
                > caps.maxCodedExtent()
                    .height())
            throw new IllegalStateException("The encoder cannot do " + config.width + "x" + config.height);
        config.qp = Math.max(h264.minQp(), Math.min(h264.maxQp(), config.qp));
        if (encode.maxBitrate() > 0) config.bitrate = Math.min(config.bitrate, encode.maxBitrate());
        config.qualityLevel = Math.max(0, Math.min(config.qualityLevel, encode.maxQualityLevels() - 1));

        VkVideoSessionCreateInfoKHR info = VkVideoSessionCreateInfoKHR.calloc(stack)
            .sType$Default()
            .queueFamilyIndex(family)
            .pVideoProfile(profile(stack))
            .pictureFormat(format)
            .referencePictureFormat(format)
            .maxDpbSlots(2)
            .maxActiveReferencePictures(1)
            .pStdHeaderVersion(caps.stdHeaderVersion());
        info.maxCodedExtent()
            .set(codedWidth, codedHeight);
        LongBuffer p = stack.mallocLong(1);
        check(vkCreateVideoSessionKHR(device, info, null, p), "open the video encoder");
        session = p.get(0);

        IntBuffer n = stack.mallocInt(1);
        vkGetVideoSessionMemoryRequirementsKHR(device, session, n, null);
        VkVideoSessionMemoryRequirementsKHR.Buffer needs = VkVideoSessionMemoryRequirementsKHR.calloc(n.get(0), stack);
        for (int i = 0; i < n.get(0); i++) needs.get(i)
            .sType$Default();
        vkGetVideoSessionMemoryRequirementsKHR(device, session, n, needs);
        VkBindVideoSessionMemoryInfoKHR.Buffer binds = VkBindVideoSessionMemoryInfoKHR.calloc(n.get(0), stack);
        sessionMemory = new long[n.get(0)];
        for (int i = 0; i < n.get(0); i++) {
            VkMemoryRequirements r = needs.get(i)
                .memoryRequirements();
            sessionMemory[i] = allocate(stack, r, 0, 0);
            binds.get(i)
                .sType$Default()
                .memoryBindIndex(
                    needs.get(i)
                        .memoryBindIndex())
                .memory(sessionMemory[i])
                .memorySize(r.size());
        }
        check(vkBindVideoSessionMemoryKHR(device, session, binds), "give the video encoder memory");
    }

    private byte[] createParameters(MemoryStack stack) {
        // NVIDIA's driver (621.24) refuses 4:4:4 with CABAC, so full colour uses CAVLC too.
        boolean cabac = config.high && !config.yuv444;
        StdVideoH264SequenceParameterSetVui vui = StdVideoH264SequenceParameterSetVui.calloc(stack)
            .video_format((byte) 5)
            .colour_primaries((byte) (config.bt601 ? 6 : 1))
            .transfer_characteristics((byte) (config.bt601 ? 6 : 1))
            .matrix_coefficients((byte) (config.bt601 ? 6 : 1))
            .num_units_in_tick(1)
            .time_scale(config.fps * 2)
            .max_num_reorder_frames((byte) 0)
            .max_dec_frame_buffering((byte) 1);
        vui.flags()
            .video_signal_type_present_flag(true)
            .video_full_range_flag(config.fullRange)
            .color_description_present_flag(true)
            .timing_info_present_flag(true)
            .fixed_frame_rate_flag(true)
            .bitstream_restriction_flag(true);
        StdVideoH264SequenceParameterSet.Buffer sps = StdVideoH264SequenceParameterSet.calloc(1, stack);
        StdVideoH264SequenceParameterSet s = sps.get(0);
        int unit = config.yuv444 ? 1 : 2;
        s.profile_idc(profileIdc())
            .level_idc(STD_VIDEO_H264_LEVEL_IDC_5_2)
            .chroma_format_idc(
                config.yuv444 ? STD_VIDEO_H264_CHROMA_FORMAT_IDC_444 : STD_VIDEO_H264_CHROMA_FORMAT_IDC_420)
            .log2_max_frame_num_minus4((byte) 12)
            .pic_order_cnt_type(STD_VIDEO_H264_POC_TYPE_0)
            .log2_max_pic_order_cnt_lsb_minus4((byte) 12)
            .max_num_ref_frames((byte) 1)
            .pic_width_in_mbs_minus1(codedWidth / 16 - 1)
            .pic_height_in_map_units_minus1(codedHeight / 16 - 1)
            .frame_crop_right_offset((codedWidth - config.width) / unit)
            .frame_crop_bottom_offset((codedHeight - config.height) / unit)
            .pSequenceParameterSetVui(vui);
        s.flags()
            .direct_8x8_inference_flag(true)
            .frame_mbs_only_flag(true)
            .frame_cropping_flag(codedWidth != config.width || codedHeight != config.height)
            .vui_parameters_present_flag(true);
        StdVideoH264PictureParameterSet.Buffer pps = StdVideoH264PictureParameterSet.calloc(1, stack);
        pps.get(0)
            .flags()
            .entropy_coding_mode_flag(cabac)
            .transform_8x8_mode_flag(config.high || config.yuv444)
            .deblocking_filter_control_present_flag(true);
        VkVideoEncodeH264SessionParametersAddInfoKHR add = VkVideoEncodeH264SessionParametersAddInfoKHR.calloc(stack)
            .sType$Default()
            .stdSPSCount(1)
            .pStdSPSs(sps)
            .stdPPSCount(1)
            .pStdPPSs(pps);
        VkVideoEncodeQualityLevelInfoKHR quality = VkVideoEncodeQualityLevelInfoKHR.calloc(stack)
            .sType$Default()
            .qualityLevel(config.qualityLevel);
        VkVideoEncodeH264SessionParametersCreateInfoKHR h264 = VkVideoEncodeH264SessionParametersCreateInfoKHR
            .calloc(stack)
            .sType$Default()
            .maxStdSPSCount(1)
            .maxStdPPSCount(1)
            .pParametersAddInfo(add)
            .pNext(quality.address());
        LongBuffer p = stack.mallocLong(1);
        check(
            vkCreateVideoSessionParametersKHR(
                device,
                VkVideoSessionParametersCreateInfoKHR.calloc(stack)
                    .sType$Default()
                    .pNext(h264.address())
                    .videoSession(session),
                null,
                p),
            "set up the video format");
        parameters = p.get(0);

        VkVideoEncodeH264SessionParametersGetInfoKHR which = VkVideoEncodeH264SessionParametersGetInfoKHR.calloc(stack)
            .sType$Default()
            .writeStdSPS(true)
            .writeStdPPS(true);
        VkVideoEncodeSessionParametersGetInfoKHR get = VkVideoEncodeSessionParametersGetInfoKHR.calloc(stack)
            .sType$Default()
            .pNext(which.address())
            .videoSessionParameters(parameters);
        PointerBuffer size = stack.mallocPointer(1);
        check(vkGetEncodedVideoSessionParametersKHR(device, get, null, size, null), "read the video header");
        ByteBuffer data = stack.malloc((int) size.get(0));
        check(vkGetEncodedVideoSessionParametersKHR(device, get, null, size, data), "read the video header");
        byte[] bytes = new byte[(int) size.get(0)];
        data.get(bytes);
        return bytes;
    }

    private void createPictures(MemoryStack stack) {
        for (int i = 0; i < inputImages.length; i++) {
            long[] made = picture(
                1,
                VK_IMAGE_USAGE_VIDEO_ENCODE_SRC_BIT_KHR | VK_IMAGE_USAGE_TRANSFER_DST_BIT,
                families);
            inputImages[i] = made[0];
            inputMemory[i] = made[1];
            inputViews[i] = view(made[0], 0);
        }
        long[] made = picture(2, VK_IMAGE_USAGE_VIDEO_ENCODE_DPB_BIT_KHR, new int[1]);
        dpbImage = made[0];
        dpbMemory = made[1];
        for (int i = 0; i < 2; i++) dpbViews[i] = view(dpbImage, i);
    }

    private long[] picture(int layers, int usage, int[] shared) {
        try (MemoryStack stack = stackPush()) {
            VkImageCreateInfo info = VkImageCreateInfo.calloc(stack)
                .sType$Default()
                .pNext(profileList(stack).address())
                .imageType(VK_IMAGE_TYPE_2D)
                .format(format)
                .mipLevels(1)
                .arrayLayers(layers)
                .samples(VK_SAMPLE_COUNT_1_BIT)
                .tiling(VK_IMAGE_TILING_OPTIMAL)
                .usage(usage)
                .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            info.extent()
                .set(codedWidth, codedHeight, 1);
            if (shared.length > 1) info.sharingMode(VK_SHARING_MODE_CONCURRENT)
                .queueFamilyIndexCount(shared.length)
                .pQueueFamilyIndices(stack.ints(shared));
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateImage(device, info, null, p), "create a video picture");
            long image = p.get(0);
            VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
            vkGetImageMemoryRequirements(device, image, needs);
            long memory = allocate(stack, needs, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, 0);
            check(vkBindImageMemory(device, image, memory, 0), "bind a video picture");
            return new long[] { image, memory };
        }
    }

    private long view(long image, int layer) {
        try (MemoryStack stack = stackPush()) {
            VkImageViewCreateInfo info = VkImageViewCreateInfo.calloc(stack)
                .sType$Default()
                .image(image)
                .viewType(VK_IMAGE_VIEW_TYPE_2D)
                .format(format);
            info.subresourceRange()
                .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                .levelCount(1)
                .baseArrayLayer(layer)
                .layerCount(1);
            LongBuffer p = stack.mallocLong(1);
            check(vkCreateImageView(device, info, null, p), "create a video picture view");
            return p.get(0);
        }
    }

    private void createSlots(MemoryStack stack, int family) {
        LongBuffer p = stack.mallocLong(1);
        check(
            vkCreateCommandPool(
                device,
                VkCommandPoolCreateInfo.calloc(stack)
                    .sType$Default()
                    .flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
                    .queueFamilyIndex(family),
                null,
                p),
            "create a command pool");
        pool = p.get(0);
        VkQueryPoolVideoEncodeFeedbackCreateInfoKHR feedback = VkQueryPoolVideoEncodeFeedbackCreateInfoKHR.calloc(stack)
            .sType$Default()
            .pNext(profile(stack).address())
            .encodeFeedbackFlags(
                VK_VIDEO_ENCODE_FEEDBACK_BITSTREAM_BUFFER_OFFSET_BIT_KHR
                    | VK_VIDEO_ENCODE_FEEDBACK_BITSTREAM_BYTES_WRITTEN_BIT_KHR);
        check(
            vkCreateQueryPool(
                device,
                VkQueryPoolCreateInfo.calloc(stack)
                    .sType$Default()
                    .pNext(feedback.address())
                    .queryType(VK_QUERY_TYPE_VIDEO_ENCODE_FEEDBACK_KHR)
                    .queryCount(slots.length),
                null,
                p),
            "create a query pool");
        queries = p.get(0);
        PointerBuffer cmds = stack.mallocPointer(slots.length);
        check(
            vkAllocateCommandBuffers(
                device,
                VkCommandBufferAllocateInfo.calloc(stack)
                    .sType$Default()
                    .commandPool(pool)
                    .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                    .commandBufferCount(slots.length),
                cmds),
            "allocate command buffers");
        for (int i = 0; i < slots.length; i++) slots[i] = createSlot(new VkCommandBuffer(cmds.get(i), device), i);
    }

    private Slot createSlot(VkCommandBuffer cmd, int index) {
        Slot s = slots[index] = new Slot();
        s.cmd = cmd;
        try (MemoryStack stack = stackPush()) {
            LongBuffer p = stack.mallocLong(1);
            check(
                vkCreateFence(
                    device,
                    VkFenceCreateInfo.calloc(stack)
                        .sType$Default(),
                    null,
                    p),
                "create a fence");
            s.fence = p.get(0);
            check(
                vkCreateBuffer(
                    device,
                    VkBufferCreateInfo.calloc(stack)
                        .sType$Default()
                        .pNext(profileList(stack).address())
                        .size(bufferSize)
                        .usage(VK_BUFFER_USAGE_VIDEO_ENCODE_DST_BIT_KHR),
                    null,
                    p),
                "create a video buffer");
            s.buffer = p.get(0);
            VkMemoryRequirements needs = VkMemoryRequirements.malloc(stack);
            vkGetBufferMemoryRequirements(device, s.buffer, needs);
            s.memory = allocate(
                stack,
                needs,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                VK_MEMORY_PROPERTY_HOST_CACHED_BIT);
            check(vkBindBufferMemory(device, s.buffer, s.memory, 0), "bind a video buffer");
            PointerBuffer map = stack.mallocPointer(1);
            check(vkMapMemory(device, s.memory, 0, bufferSize, 0, map), "map a video buffer");
            s.mapped = MemoryUtil.memByteBuffer(map.get(0), bufferSize);
        }
        free.add(index);
        return s;
    }

    private long allocate(MemoryStack stack, VkMemoryRequirements needs, int required, int preferred) {
        int type = -1;
        for (int pass = 0; pass < 2 && type < 0; pass++) {
            int want = pass == 0 ? required | preferred : required;
            for (int i = 0; i < memoryTypes.memoryTypeCount() && type < 0; i++) {
                int flags = memoryTypes.memoryTypes(i)
                    .propertyFlags();
                if ((needs.memoryTypeBits() & 1 << i) != 0 && (flags & want) == want) type = i;
            }
        }
        if (type < 0) throw new IllegalStateException("No fitting graphics memory for recording");
        LongBuffer p = stack.mallocLong(1);
        check(
            vkAllocateMemory(
                device,
                VkMemoryAllocateInfo.calloc(stack)
                    .sType$Default()
                    .allocationSize(needs.size())
                    .memoryTypeIndex(type),
                null,
                p),
            "allocate video memory");
        return p.get(0);
    }

    /** True when {@link #encode} can take a picture right now. */
    public boolean ready() {
        giveBack();
        return !free.isEmpty();
    }

    public int pending() {
        return busy.size();
    }

    /** The next picture starts a new key frame. */
    public void requestKey() {
        forceKey = true;
    }

    /**
     * Encodes an input picture, which has to be in TRANSFER_DST layout. It may be written again once its packet was
     * collected.
     *
     * @param wait      a semaphore that is signalled when the picture is written, or 0
     * @param waitValue the value to wait for when it is a timeline semaphore, else 0
     */
    public void encode(int input, long tag, long wait, long waitValue) {
        giveBack();
        int index = free.remove();
        Slot slot = slots[index];
        boolean key = !started || forceKey || sinceKey >= config.keyframeEvery;
        if (key) {
            sinceKey = 0;
            idrId = idrId + 1 & 0xFFFF;
            forceKey = false;
        }
        slot.key = key;
        slot.tag = tag;
        int setup = sinceKey & 1, reference = setup ^ 1;
        try (MemoryStack stack = stackPush()) {
            check(
                vkBeginCommandBuffer(
                    slot.cmd,
                    VkCommandBufferBeginInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)),
                "begin encoding");
            vkCmdResetQueryPool(slot.cmd, queries, index, 1);
            barriers(stack, slot.cmd, inputImages[input]);

            VkVideoReferenceSlotInfoKHR.Buffer begin = VkVideoReferenceSlotInfoKHR.calloc(key ? 1 : 2, stack);
            VkVideoReferenceSlotInfoKHR setupInfo = VkVideoReferenceSlotInfoKHR.calloc(stack);
            reference(stack, setupInfo, setup, sinceKey, key);
            reference(stack, begin.get(0), setup, sinceKey, key);
            begin.get(0)
                .slotIndex(-1);
            if (!key) reference(stack, begin.get(1), reference, sinceKey - 1, sinceKey == 1);

            VkVideoBeginCodingInfoKHR coding = VkVideoBeginCodingInfoKHR.calloc(stack)
                .sType$Default()
                .videoSession(session)
                .videoSessionParameters(parameters)
                .pReferenceSlots(begin);
            VkVideoEncodeRateControlInfoKHR rate = rateControl(stack);
            if (started) coding.pNext(rate.address());
            vkCmdBeginVideoCodingKHR(slot.cmd, coding);
            if (!started) {
                VkVideoEncodeQualityLevelInfoKHR quality = VkVideoEncodeQualityLevelInfoKHR.calloc(stack)
                    .sType$Default()
                    .qualityLevel(config.qualityLevel)
                    .pNext(rate.address());
                vkCmdControlVideoCodingKHR(
                    slot.cmd,
                    VkVideoCodingControlInfoKHR.calloc(stack)
                        .sType$Default()
                        .pNext(quality.address())
                        .flags(
                            VK_VIDEO_CODING_CONTROL_RESET_BIT_KHR | VK_VIDEO_CODING_CONTROL_ENCODE_QUALITY_LEVEL_BIT_KHR
                                | VK_VIDEO_CODING_CONTROL_ENCODE_RATE_CONTROL_BIT_KHR));
                started = true;
            }
            vkCmdBeginQuery(slot.cmd, queries, index, 0);
            vkCmdEncodeVideoKHR(slot.cmd, encodeInfo(stack, slot, input, key, setupInfo, begin, reference));
            vkCmdEndQuery(slot.cmd, queries, index);
            vkCmdEndVideoCodingKHR(
                slot.cmd,
                VkVideoEndCodingInfoKHR.calloc(stack)
                    .sType$Default());
            check(vkEndCommandBuffer(slot.cmd), "end encoding");

            VkSubmitInfo submit = VkSubmitInfo.calloc(stack)
                .sType$Default()
                .pCommandBuffers(stack.pointers(slot.cmd));
            if (wait != 0) {
                submit.waitSemaphoreCount(1)
                    .pWaitSemaphores(stack.longs(wait))
                    .pWaitDstStageMask(stack.ints(VK_PIPELINE_STAGE_ALL_COMMANDS_BIT));
                if (waitValue != 0) submit.pNext(
                    VkTimelineSemaphoreSubmitInfo.calloc(stack)
                        .sType$Default()
                        .waitSemaphoreValueCount(1)
                        .pWaitSemaphoreValues(stack.longs(waitValue))
                        .address());
            }
            vkResetFences(device, slot.fence);
            check(vkQueueSubmit(queue, submit, slot.fence), "submit a picture to the encoder");
        }
        sinceKey++;
        busy.add(index);
    }

    private void barriers(MemoryStack stack, VkCommandBuffer cmd, long input) {
        VkImageMemoryBarrier2.Buffer b = VkImageMemoryBarrier2.calloc(2, stack);
        b.get(0)
            .sType$Default()
            .srcStageMask(VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT)
            .dstStageMask(VK_PIPELINE_STAGE_2_VIDEO_ENCODE_BIT_KHR)
            .dstAccessMask(VK_ACCESS_2_VIDEO_ENCODE_READ_BIT_KHR)
            .oldLayout(VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
            .newLayout(VK_IMAGE_LAYOUT_VIDEO_ENCODE_SRC_KHR)
            .image(input);
        b.get(1)
            .sType$Default()
            .srcStageMask(VK_PIPELINE_STAGE_2_VIDEO_ENCODE_BIT_KHR)
            .srcAccessMask(VK_ACCESS_2_VIDEO_ENCODE_WRITE_BIT_KHR)
            .dstStageMask(VK_PIPELINE_STAGE_2_VIDEO_ENCODE_BIT_KHR)
            .dstAccessMask(VK_ACCESS_2_VIDEO_ENCODE_READ_BIT_KHR | VK_ACCESS_2_VIDEO_ENCODE_WRITE_BIT_KHR)
            .oldLayout(started ? VK_IMAGE_LAYOUT_VIDEO_ENCODE_DPB_KHR : VK_IMAGE_LAYOUT_UNDEFINED)
            .newLayout(VK_IMAGE_LAYOUT_VIDEO_ENCODE_DPB_KHR)
            .image(dpbImage);
        for (int i = 0; i < 2; i++) b.get(i)
            .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
            .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
            .subresourceRange()
            .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
            .levelCount(1)
            .layerCount(i + 1);
        vkCmdPipelineBarrier2(
            cmd,
            VkDependencyInfo.calloc(stack)
                .sType$Default()
                .pImageMemoryBarriers(b));
    }

    private void reference(MemoryStack stack, VkVideoReferenceSlotInfoKHR out, int slot, int number, boolean key) {
        StdVideoEncodeH264ReferenceInfo std = StdVideoEncodeH264ReferenceInfo.calloc(stack)
            .primary_pic_type(key ? STD_VIDEO_H264_PICTURE_TYPE_IDR : STD_VIDEO_H264_PICTURE_TYPE_P)
            .FrameNum(number & 0xFFFF)
            .PicOrderCnt(number * 2 & 0xFFFF);
        VkVideoEncodeH264DpbSlotInfoKHR h264 = VkVideoEncodeH264DpbSlotInfoKHR.calloc(stack)
            .sType$Default()
            .pStdReferenceInfo(std);
        out.sType$Default()
            .pNext(h264.address())
            .slotIndex(slot)
            .pPictureResource(resource(stack, dpbViews[slot]));
    }

    private VkVideoPictureResourceInfoKHR resource(MemoryStack stack, long view) {
        VkVideoPictureResourceInfoKHR r = VkVideoPictureResourceInfoKHR.calloc(stack)
            .sType$Default()
            .imageViewBinding(view);
        r.codedExtent()
            .set(codedWidth, codedHeight);
        return r;
    }

    private VkVideoEncodeRateControlInfoKHR rateControl(MemoryStack stack) {
        VkVideoEncodeRateControlInfoKHR rate = VkVideoEncodeRateControlInfoKHR.calloc(stack)
            .sType$Default();
        if (config.rate == Rate.CQP) return rate.rateControlMode(VK_VIDEO_ENCODE_RATE_CONTROL_MODE_DISABLED_BIT_KHR);
        VkVideoEncodeRateControlLayerInfoKHR.Buffer layer = VkVideoEncodeRateControlLayerInfoKHR.calloc(1, stack);
        layer.get(0)
            .sType$Default()
            .pNext(
                VkVideoEncodeH264RateControlLayerInfoKHR.calloc(stack)
                    .sType$Default()
                    .address())
            .averageBitrate(config.bitrate)
            .maxBitrate(config.rate == Rate.CBR ? config.bitrate : config.bitrate * 3 / 2)
            .frameRateNumerator(config.fps)
            .frameRateDenominator(1);
        VkVideoEncodeH264RateControlInfoKHR h264 = VkVideoEncodeH264RateControlInfoKHR.calloc(stack)
            .sType$Default()
            .flags(VK_VIDEO_ENCODE_H264_RATE_CONTROL_REGULAR_GOP_BIT_KHR)
            .gopFrameCount(config.keyframeEvery)
            .idrPeriod(config.keyframeEvery)
            .temporalLayerCount(1);
        return rate.pNext(h264.address())
            .rateControlMode(
                config.rate == Rate.CBR ? VK_VIDEO_ENCODE_RATE_CONTROL_MODE_CBR_BIT_KHR
                    : VK_VIDEO_ENCODE_RATE_CONTROL_MODE_VBR_BIT_KHR)
            .pLayers(layer)
            .virtualBufferSizeInMs(1000)
            .initialVirtualBufferSizeInMs(500);
    }

    private VkVideoEncodeInfoKHR encodeInfo(MemoryStack stack, Slot slot, int input, boolean key,
        VkVideoReferenceSlotInfoKHR setup, VkVideoReferenceSlotInfoKHR.Buffer begin, int reference) {
        StdVideoEncodeH264PictureInfo std = StdVideoEncodeH264PictureInfo.calloc(stack)
            .idr_pic_id((short) idrId)
            .primary_pic_type(key ? STD_VIDEO_H264_PICTURE_TYPE_IDR : STD_VIDEO_H264_PICTURE_TYPE_P)
            .frame_num(sinceKey & 0xFFFF)
            .PicOrderCnt(sinceKey * 2 & 0xFFFF);
        std.flags()
            .IdrPicFlag(key)
            .is_reference(true);
        StdVideoEncodeH264ReferenceListsInfo lists = StdVideoEncodeH264ReferenceListsInfo.calloc(stack);
        for (int i = 0; i < STD_VIDEO_H264_MAX_NUM_LIST_REF; i++) {
            lists.RefPicList0(i, (byte) 0xFF);
            lists.RefPicList1(i, (byte) 0xFF);
        }
        if (!key) lists.RefPicList0(0, (byte) reference);
        std.pRefLists(lists);
        VkVideoEncodeH264NaluSliceInfoKHR.Buffer slice = VkVideoEncodeH264NaluSliceInfoKHR.calloc(1, stack);
        slice.get(0)
            .sType$Default()
            .constantQp(config.rate == Rate.CQP ? config.qp : 0)
            .pStdSliceHeader(
                StdVideoEncodeH264SliceHeader.calloc(stack)
                    .slice_type(key ? STD_VIDEO_H264_SLICE_TYPE_I : STD_VIDEO_H264_SLICE_TYPE_P));
        VkVideoEncodeH264PictureInfoKHR h264 = VkVideoEncodeH264PictureInfoKHR.calloc(stack)
            .sType$Default()
            .pNaluSliceEntries(slice)
            .pStdPictureInfo(std);
        VkVideoEncodeInfoKHR info = VkVideoEncodeInfoKHR.calloc(stack)
            .sType$Default()
            .pNext(h264.address())
            .dstBuffer(slot.buffer)
            .dstBufferRange(bufferSize)
            .pSetupReferenceSlot(setup);
        info.srcPictureResource(resource(stack, inputViews[input]));
        if (!key) info.pReferenceSlots(
            VkVideoReferenceSlotInfoKHR.create(
                begin.get(1)
                    .address(),
                1));
        return info;
    }

    /** The oldest finished picture, in order, or null when none is finished within the time. */
    public Packet collect(long timeoutNanos) {
        giveBack();
        if (busy.isEmpty()) return null;
        int index = busy.peek();
        Slot slot = slots[index];
        int r = vkWaitForFences(device, slot.fence, true, timeoutNanos);
        if (r == VK_TIMEOUT) return null;
        check(r, "wait for the encoder");
        try (MemoryStack stack = stackPush()) {
            IntBuffer result = stack.callocInt(3);
            check(
                vkGetQueryPoolResults(
                    device,
                    queries,
                    index,
                    1,
                    result,
                    12,
                    VK_QUERY_RESULT_WITH_STATUS_BIT_KHR | VK_QUERY_RESULT_WAIT_BIT),
                "read the encoder's result");
            if (result.get(2) <= 0)
                throw new IllegalStateException("The video encoder failed (status " + result.get(2) + ")");
            packet.data = MemoryUtil.memSlice(slot.mapped, result.get(0), result.get(1));
        }
        packet.key = slot.key;
        packet.tag = slot.tag;
        busy.remove();
        returned = index;
        return packet;
    }

    private void giveBack() {
        if (returned >= 0) free.add(returned);
        returned = -1;
    }

    /** Frees everything; the graphics card must be done with the input pictures. */
    public void destroy() {
        if (!busy.isEmpty()) vkQueueWaitIdle(queue);
        for (Slot s : slots) {
            if (s == null) continue;
            vkDestroyFence(device, s.fence, null);
            vkDestroyBuffer(device, s.buffer, null);
            vkFreeMemory(device, s.memory, null);
        }
        vkDestroyCommandPool(device, pool, null);
        vkDestroyQueryPool(device, queries, null);
        for (int i = 0; i < inputImages.length; i++) {
            vkDestroyImageView(device, inputViews[i], null);
            vkDestroyImage(device, inputImages[i], null);
            vkFreeMemory(device, inputMemory[i], null);
        }
        for (long v : dpbViews) vkDestroyImageView(device, v, null);
        vkDestroyImage(device, dpbImage, null);
        vkFreeMemory(device, dpbMemory, null);
        if (parameters != 0) vkDestroyVideoSessionParametersKHR(device, parameters, null);
        if (session != 0) vkDestroyVideoSessionKHR(device, session, null);
        if (sessionMemory != null) for (long m : sessionMemory) vkFreeMemory(device, m, null);
        memoryTypes.free();
    }

    private static void check(int result, String what) {
        if (result != VK_SUCCESS)
            throw new IllegalStateException("Could not " + what + " (Vulkan error " + result + ")");
    }
}
