package com.clientm.vulkan.meclipse;

import static org.lwjgl.vulkan.KHRVideoEncodeAV1.*;
import static org.lwjgl.vulkan.video.STDVulkanVideoCodecAV1.*;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkVideoEncodeAV1CapabilitiesKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1DpbSlotInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1PictureInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1ProfileInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1RateControlInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1RateControlLayerInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeAV1SessionParametersCreateInfoKHR;
import org.lwjgl.vulkan.video.StdVideoAV1ColorConfig;
import org.lwjgl.vulkan.video.StdVideoAV1LoopFilter;
import org.lwjgl.vulkan.video.StdVideoAV1Quantization;
import org.lwjgl.vulkan.video.StdVideoAV1SequenceHeader;
import org.lwjgl.vulkan.video.StdVideoEncodeAV1OperatingPointInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeAV1PictureInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeAV1ReferenceInfo;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** AV1: the smallest files, on new cards only (GeForce RTX 40, Radeon RX 7000, Arc and later). */
@Lwjgl3Aware
final class Av1Codec extends VideoCodec {

    private VkVideoEncodeAV1CapabilitiesKHR limits;
    private int level, quantizer, mostQuantizer;
    private boolean bigBlocks;
    /** The numbers of the pictures in AV1's eight reference places; the first two are used like our two slots. */
    private final int[] kept = new int[STD_VIDEO_AV1_NUM_REF_FRAMES];

    Av1Codec(VideoEncoder.Config config) {
        super(config);
    }

    @Override
    int blockSize() {
        // AV1 pictures can have any even size.
        return 2;
    }

    @Override
    long profile(MemoryStack stack, long next) {
        return VkVideoEncodeAV1ProfileInfoKHR.calloc(stack)
            .sType$Default()
            .stdProfile(config.yuv444 ? STD_VIDEO_AV1_PROFILE_HIGH : STD_VIDEO_AV1_PROFILE_MAIN)
            .pNext(next)
            .address();
    }

    @Override
    long limits(MemoryStack stack) {
        limits = VkVideoEncodeAV1CapabilitiesKHR.calloc(stack)
            .sType$Default();
        return limits.address();
    }

    @Override
    void applyLimits() {
        // The same 0 to 51 scale as the other formats, on AV1's own of 0 to 255.
        quantizer = Math.max(limits.minQIndex(), Math.min(limits.maxQIndex(), config.qp * 5));
        mostQuantizer = Math.max(quantizer, limits.maxQIndex());
        level = Math.min(limits.maxLevel(), STD_VIDEO_AV1_LEVEL_6_2);
        bigBlocks = (limits.superblockSizes() & VK_VIDEO_ENCODE_AV1_SUPERBLOCK_SIZE_64_BIT_KHR) == 0;
        limits = null;
    }

    @Override
    long parameters(MemoryStack stack, long next) {
        int color = config.bt601 ? 6 : 1;
        byte half = (byte) (config.yuv444 ? 0 : 1);
        StdVideoAV1ColorConfig colors = StdVideoAV1ColorConfig.calloc(stack)
            .BitDepth((byte) 8)
            .subsampling_x(half)
            .subsampling_y(half)
            .color_primaries(color)
            .transfer_characteristics(config.transfer())
            .matrix_coefficients(color);
        colors.flags()
            .color_range(config.fullRange)
            .color_description_present_flag(true);
        StdVideoAV1SequenceHeader header = StdVideoAV1SequenceHeader.calloc(stack)
            .seq_profile(config.yuv444 ? STD_VIDEO_AV1_PROFILE_HIGH : STD_VIDEO_AV1_PROFILE_MAIN)
            .frame_width_bits_minus_1((byte) 15)
            .frame_height_bits_minus_1((byte) 15)
            .max_frame_width_minus_1((short) (config.width - 1))
            .max_frame_height_minus_1((short) (config.height - 1))
            .order_hint_bits_minus_1((byte) 7)
            .seq_force_integer_mv((byte) STD_VIDEO_AV1_SELECT_INTEGER_MV)
            .seq_force_screen_content_tools((byte) STD_VIDEO_AV1_SELECT_SCREEN_CONTENT_TOOLS)
            .pColorConfig(colors);
        header.flags()
            .use_128x128_superblock(bigBlocks)
            .enable_order_hint(true);
        StdVideoEncodeAV1OperatingPointInfo.Buffer point = StdVideoEncodeAV1OperatingPointInfo.calloc(1, stack);
        point.get(0)
            .seq_level_idx((byte) level);
        return VkVideoEncodeAV1SessionParametersCreateInfoKHR.calloc(stack)
            .sType$Default()
            .pStdSequenceHeader(header)
            .stdOperatingPointCount(1)
            .pStdOperatingPoints(point)
            .pNext(next)
            .address();
    }

    @Override
    long headers(MemoryStack stack) {
        return 0;
    }

    @Override
    long reference(MemoryStack stack, int number, boolean key) {
        StdVideoEncodeAV1ReferenceInfo std = StdVideoEncodeAV1ReferenceInfo.calloc(stack)
            .frame_type(key ? STD_VIDEO_AV1_FRAME_TYPE_KEY : STD_VIDEO_AV1_FRAME_TYPE_INTER)
            .OrderHint((byte) number);
        return VkVideoEncodeAV1DpbSlotInfoKHR.calloc(stack)
            .sType$Default()
            .pStdReferenceInfo(std)
            .address();
    }

    @Override
    long rateLayer(MemoryStack stack) {
        return VkVideoEncodeAV1RateControlLayerInfoKHR.calloc(stack)
            .sType$Default()
            .address();
    }

    @Override
    long rate(MemoryStack stack) {
        return VkVideoEncodeAV1RateControlInfoKHR.calloc(stack)
            .sType$Default()
            .flags(VK_VIDEO_ENCODE_AV1_RATE_CONTROL_REGULAR_GOP_BIT_KHR)
            .gopFrameCount(config.keyframeEvery)
            .keyFramePeriod(config.keyframeEvery)
            .temporalLayerCount(1)
            .address();
    }

    @Override
    long picture(MemoryStack stack, int number, boolean key, int keyCount, int setup, int[] references) {
        int q = config.rate == VideoEncoder.Rate.CQP ? Math.min(mostQuantizer, quantizer + config.saving * 5) : 0;
        StdVideoAV1Quantization quantization = StdVideoAV1Quantization.calloc(stack)
            .base_q_idx((byte) q);
        StdVideoAV1LoopFilter filter = StdVideoAV1LoopFilter.calloc(stack)
            .loop_filter_ref_deltas(0, (byte) 1)
            .loop_filter_ref_deltas(4, (byte) -1)
            .loop_filter_ref_deltas(6, (byte) -1)
            .loop_filter_ref_deltas(7, (byte) -1);
        StdVideoEncodeAV1PictureInfo std = StdVideoEncodeAV1PictureInfo.calloc(stack)
            .frame_type(key ? STD_VIDEO_AV1_FRAME_TYPE_KEY : STD_VIDEO_AV1_FRAME_TYPE_INTER)
            .order_hint((byte) number)
            .primary_ref_frame((byte) (key ? STD_VIDEO_AV1_PRIMARY_REF_NONE : 0))
            .refresh_frame_flags((byte) (key ? 0xFF : 1 << setup))
            .render_width_minus_1((short) (config.width - 1))
            .render_height_minus_1((short) (config.height - 1))
            .interpolation_filter(STD_VIDEO_AV1_INTERPOLATION_FILTER_EIGHTTAP)
            .TxMode(STD_VIDEO_AV1_TX_MODE_SELECT)
            .pQuantization(quantization)
            .pLoopFilter(filter);
        std.flags()
            .error_resilient_mode(key)
            .show_frame(true);
        VkVideoEncodeAV1PictureInfoKHR info = VkVideoEncodeAV1PictureInfoKHR.calloc(stack)
            .sType$Default()
            .predictionMode(
                key ? VK_VIDEO_ENCODE_AV1_PREDICTION_MODE_INTRA_ONLY_KHR
                    : VK_VIDEO_ENCODE_AV1_PREDICTION_MODE_SINGLE_REFERENCE_KHR)
            .rateControlGroup(
                key ? VK_VIDEO_ENCODE_AV1_RATE_CONTROL_GROUP_INTRA_KHR
                    : VK_VIDEO_ENCODE_AV1_RATE_CONTROL_GROUP_PREDICTIVE_KHR)
            .constantQIndex(q);
        for (int i = 0; i < 8; i++) std.ref_order_hint(i, (byte) kept[i]);
        // All seven names stand for the one picture there is; only the first (LAST) is predicted from.
        for (int i = 0; i < 7; i++) {
            std.ref_frame_idx(i, (byte) (key ? 0 : references[0]));
            info.referenceNameSlotIndices(i, key || i > 0 ? -1 : references[0]);
        }
        if (key) java.util.Arrays.fill(kept, number);
        else kept[setup] = number;
        return info.pStdPictureInfo(std)
            .address();
    }
}
