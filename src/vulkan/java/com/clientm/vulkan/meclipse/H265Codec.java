package com.clientm.vulkan.meclipse;

import static org.lwjgl.vulkan.KHRVideoEncodeH265.*;
import static org.lwjgl.vulkan.video.STDVulkanVideoCodecH265.*;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkVideoEncodeH265CapabilitiesKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265DpbSlotInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265NaluSliceSegmentInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265PictureInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265ProfileInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265RateControlInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265RateControlLayerInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265SessionParametersAddInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265SessionParametersCreateInfoKHR;
import org.lwjgl.vulkan.VkVideoEncodeH265SessionParametersGetInfoKHR;
import org.lwjgl.vulkan.video.StdVideoEncodeH265PictureInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH265ReferenceInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH265ReferenceModifications;
import org.lwjgl.vulkan.video.StdVideoEncodeH265SliceSegmentHeader;
import org.lwjgl.vulkan.video.StdVideoH265DecPicBufMgr;
import org.lwjgl.vulkan.video.StdVideoH265PictureParameterSet;
import org.lwjgl.vulkan.video.StdVideoH265ProfileTierLevel;
import org.lwjgl.vulkan.video.StdVideoH265SequenceParameterSet;
import org.lwjgl.vulkan.video.StdVideoH265SequenceParameterSetVui;
import org.lwjgl.vulkan.video.StdVideoH265ShortTermRefPicSet;
import org.lwjgl.vulkan.video.StdVideoH265VideoParameterSet;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** H.265 (HEVC): smaller files than H.264 at the same quality, but fewer programs open them. */
@Lwjgl3Aware
final class H265Codec extends VideoCodec {

    private VkVideoEncodeH265CapabilitiesKHR limits;
    private int level, blockLog2, transformMin, transformMax;

    private int maxQp = 51;

    H265Codec(VideoEncoder.Config config) {
        super(config);
    }

    @Override
    int blockSize() {
        return 16;
    }

    private int profileIdc() {
        return config.yuv444 ? STD_VIDEO_H265_PROFILE_IDC_FORMAT_RANGE_EXTENSIONS : STD_VIDEO_H265_PROFILE_IDC_MAIN;
    }

    @Override
    long profile(MemoryStack stack, long next) {
        return VkVideoEncodeH265ProfileInfoKHR.calloc(stack)
            .sType$Default()
            .stdProfileIdc(profileIdc())
            .pNext(next)
            .address();
    }

    @Override
    long limits(MemoryStack stack) {
        limits = VkVideoEncodeH265CapabilitiesKHR.calloc(stack)
            .sType$Default();
        return limits.address();
    }

    @Override
    void applyLimits() {
        maxQp = limits.maxQp();
        config.qp = Math.max(limits.minQp(), Math.min(limits.maxQp(), config.qp));
        // 12 is level 6.2, the highest; LWJGL has no name for it.
        level = Math.min(limits.maxLevelIdc(), 12);
        // The flags stand for 16, 32, 64 and for 4, 8, 16, 32.
        blockLog2 = 4 + log2(Integer.highestOneBit(limits.ctbSizes()));
        transformMin = 2 + log2(Integer.lowestOneBit(limits.transformBlockSizes()));
        transformMax = Math.min(blockLog2, 2 + log2(Integer.highestOneBit(limits.transformBlockSizes())));
        limits = null;
    }

    private static int log2(int bit) {
        return Integer.numberOfTrailingZeros(Math.max(1, bit));
    }

    @Override
    long parameters(MemoryStack stack, long next) {
        int width = (config.width + 15) & ~15, height = (config.height + 15) & ~15;
        byte color = (byte) (config.bt601 ? 6 : 1);
        StdVideoH265ProfileTierLevel level = StdVideoH265ProfileTierLevel.calloc(stack)
            .general_profile_idc(profileIdc())
            .general_level_idc(this.level);
        level.flags()
            .general_tier_flag(true)
            .general_progressive_source_flag(true)
            .general_frame_only_constraint_flag(true);
        StdVideoH265DecPicBufMgr kept = StdVideoH265DecPicBufMgr.calloc(stack)
            .max_dec_pic_buffering_minus1(0, (byte) 1);

        StdVideoH265VideoParameterSet.Buffer vps = StdVideoH265VideoParameterSet.calloc(1, stack);
        vps.get(0)
            .vps_num_units_in_tick(1)
            .vps_time_scale(config.fps)
            .pDecPicBufMgr(kept)
            .pProfileTierLevel(level);
        vps.get(0)
            .flags()
            .vps_temporal_id_nesting_flag(true)
            .vps_sub_layer_ordering_info_present_flag(true)
            .vps_timing_info_present_flag(true);

        StdVideoH265SequenceParameterSetVui vui = StdVideoH265SequenceParameterSetVui.calloc(stack)
            .video_format((byte) 5)
            .colour_primaries(color)
            .transfer_characteristics((byte) config.transfer())
            .matrix_coeffs(color)
            .vui_num_units_in_tick(1)
            .vui_time_scale(config.fps);
        vui.flags()
            .video_signal_type_present_flag(true)
            .video_full_range_flag(config.fullRange)
            .colour_description_present_flag(true)
            .vui_timing_info_present_flag(true);
        // Every picture that is not a key frame uses the one before it.
        StdVideoH265ShortTermRefPicSet before = StdVideoH265ShortTermRefPicSet.calloc(stack)
            .num_negative_pics((byte) 1)
            .used_by_curr_pic_s0_flag((short) 1);
        StdVideoH265SequenceParameterSet.Buffer sps = StdVideoH265SequenceParameterSet.calloc(1, stack);
        StdVideoH265SequenceParameterSet s = sps.get(0);
        int unit = config.yuv444 ? 1 : 2;
        s.chroma_format_idc(config.yuv444 ? STD_VIDEO_H265_CHROMA_FORMAT_IDC_444 : STD_VIDEO_H265_CHROMA_FORMAT_IDC_420)
            .pic_width_in_luma_samples(width)
            .pic_height_in_luma_samples(height)
            .log2_max_pic_order_cnt_lsb_minus4((byte) 12)
            .sps_max_dec_pic_buffering_minus1((byte) 1)
            .log2_diff_max_min_luma_coding_block_size((byte) (blockLog2 - 3))
            .log2_min_luma_transform_block_size_minus2((byte) (transformMin - 2))
            .log2_diff_max_min_luma_transform_block_size((byte) (transformMax - transformMin))
            .max_transform_hierarchy_depth_inter((byte) (blockLog2 - transformMin))
            .max_transform_hierarchy_depth_intra((byte) (blockLog2 - transformMin))
            .num_short_term_ref_pic_sets((byte) 1)
            .conf_win_right_offset((width - config.width) / unit)
            .conf_win_bottom_offset((height - config.height) / unit)
            .pProfileTierLevel(level)
            .pDecPicBufMgr(kept)
            .pShortTermRefPicSet(before)
            .pSequenceParameterSetVui(vui);
        s.flags()
            .sps_temporal_id_nesting_flag(true)
            .conformance_window_flag(width != config.width || height != config.height)
            .sps_sub_layer_ordering_info_present_flag(true)
            .amp_enabled_flag(true)
            .vui_parameters_present_flag(true);

        StdVideoH265PictureParameterSet.Buffer pps = StdVideoH265PictureParameterSet.calloc(1, stack);
        pps.get(0)
            .flags()
            .cu_qp_delta_enabled_flag(true)
            .pps_loop_filter_across_slices_enabled_flag(true);
        VkVideoEncodeH265SessionParametersAddInfoKHR add = VkVideoEncodeH265SessionParametersAddInfoKHR.calloc(stack)
            .sType$Default()
            .stdVPSCount(1)
            .pStdVPSs(vps)
            .stdSPSCount(1)
            .pStdSPSs(sps)
            .stdPPSCount(1)
            .pStdPPSs(pps);
        return VkVideoEncodeH265SessionParametersCreateInfoKHR.calloc(stack)
            .sType$Default()
            .maxStdVPSCount(1)
            .maxStdSPSCount(1)
            .maxStdPPSCount(1)
            .pParametersAddInfo(add)
            .pNext(next)
            .address();
    }

    @Override
    long headers(MemoryStack stack) {
        return VkVideoEncodeH265SessionParametersGetInfoKHR.calloc(stack)
            .sType$Default()
            .writeStdVPS(true)
            .writeStdSPS(true)
            .writeStdPPS(true)
            .address();
    }

    @Override
    long reference(MemoryStack stack, int number, boolean key) {
        StdVideoEncodeH265ReferenceInfo std = StdVideoEncodeH265ReferenceInfo.calloc(stack)
            .pic_type(key ? STD_VIDEO_H265_PICTURE_TYPE_IDR : STD_VIDEO_H265_PICTURE_TYPE_P)
            .PicOrderCntVal(number);
        return VkVideoEncodeH265DpbSlotInfoKHR.calloc(stack)
            .sType$Default()
            .pStdReferenceInfo(std)
            .address();
    }

    @Override
    long rateLayer(MemoryStack stack) {
        return VkVideoEncodeH265RateControlLayerInfoKHR.calloc(stack)
            .sType$Default()
            .address();
    }

    @Override
    long rate(MemoryStack stack) {
        return VkVideoEncodeH265RateControlInfoKHR.calloc(stack)
            .sType$Default()
            .flags(VK_VIDEO_ENCODE_H265_RATE_CONTROL_REGULAR_GOP_BIT_KHR)
            .gopFrameCount(config.keyframeEvery)
            .idrPeriod(config.keyframeEvery)
            .subLayerCount(1)
            .address();
    }

    @Override
    long picture(MemoryStack stack, int number, boolean key, int keyCount, int setup, int[] references) {
        StdVideoEncodeH265ReferenceModifications lists = StdVideoEncodeH265ReferenceModifications.calloc(stack);
        for (int i = 0; i < STD_VIDEO_H265_MAX_NUM_LIST_REF; i++) {
            lists.RefPicList0(i, (byte) 0xFF);
            lists.RefPicList1(i, (byte) 0xFF);
        }
        if (!key) lists.RefPicList0(0, (byte) references[0]);
        StdVideoEncodeH265PictureInfo std = StdVideoEncodeH265PictureInfo.calloc(stack)
            .pic_type(key ? STD_VIDEO_H265_PICTURE_TYPE_IDR : STD_VIDEO_H265_PICTURE_TYPE_P)
            .PicOrderCntVal(number)
            .pRefLists(lists);
        std.flags()
            .is_reference(true)
            .IrapPicFlag(key)
            .pic_output_flag(true)
            .short_term_ref_pic_set_sps_flag(!key);
        StdVideoEncodeH265SliceSegmentHeader header = StdVideoEncodeH265SliceSegmentHeader.calloc(stack)
            .slice_type(key ? STD_VIDEO_H265_SLICE_TYPE_I : STD_VIDEO_H265_SLICE_TYPE_P)
            .MaxNumMergeCand((byte) 5);
        header.flags()
            .first_slice_segment_in_pic_flag(true)
            .collocated_from_l0_flag(true)
            .slice_loop_filter_across_slices_enabled_flag(true);
        VkVideoEncodeH265NaluSliceSegmentInfoKHR.Buffer slice = VkVideoEncodeH265NaluSliceSegmentInfoKHR
            .calloc(1, stack);
        slice.get(0)
            .sType$Default()
            .constantQp(config.rate == VideoEncoder.Rate.CQP ? Math.min(maxQp, config.qp + config.saving) : 0)
            .pStdSliceSegmentHeader(header);
        return VkVideoEncodeH265PictureInfoKHR.calloc(stack)
            .sType$Default()
            .pNaluSliceSegmentEntries(slice)
            .pStdPictureInfo(std)
            .address();
    }
}
