package com.clientm.vulkan.meclipse;

import static org.lwjgl.vulkan.KHRVideoEncodeH264.*;
import static org.lwjgl.vulkan.video.STDVulkanVideoCodecH264.*;

import org.lwjgl.system.MemoryStack;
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
import org.lwjgl.vulkan.video.StdVideoEncodeH264PictureInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264ReferenceInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264ReferenceListsInfo;
import org.lwjgl.vulkan.video.StdVideoEncodeH264SliceHeader;
import org.lwjgl.vulkan.video.StdVideoH264PictureParameterSet;
import org.lwjgl.vulkan.video.StdVideoH264SequenceParameterSet;
import org.lwjgl.vulkan.video.StdVideoH264SequenceParameterSetVui;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/** H.264: plays everywhere, and every card with a video encoder has it. */
@Lwjgl3Aware
final class H264Codec extends VideoCodec {

    private VkVideoEncodeH264CapabilitiesKHR limits;

    private int maxQp = 51, most = 1;

    H264Codec(VideoEncoder.Config config) {
        super(config);
    }

    @Override
    int blockSize() {
        return 16;
    }

    private int profileIdc() {
        return config.yuv444 ? STD_VIDEO_H264_PROFILE_IDC_HIGH_444_PREDICTIVE
            : config.high ? STD_VIDEO_H264_PROFILE_IDC_HIGH : STD_VIDEO_H264_PROFILE_IDC_BASELINE;
    }

    @Override
    long profile(MemoryStack stack, long next) {
        return VkVideoEncodeH264ProfileInfoKHR.calloc(stack)
            .sType$Default()
            .stdProfileIdc(profileIdc())
            .pNext(next)
            .address();
    }

    @Override
    int references() {
        return most;
    }

    @Override
    long limits(MemoryStack stack) {
        limits = VkVideoEncodeH264CapabilitiesKHR.calloc(stack)
            .sType$Default();
        return limits.address();
    }

    @Override
    void applyLimits() {
        maxQp = limits.maxQp();
        most = limits.maxPPictureL0ReferenceCount();
        config.qp = Math.max(limits.minQp(), Math.min(limits.maxQp(), config.qp));
        limits = null;
    }

    @Override
    long parameters(MemoryStack stack, long next) {
        int width = (config.width + 15) & ~15, height = (config.height + 15) & ~15;
        // NVIDIA's driver (621.24) refuses 4:4:4 with CABAC, so full colour uses CAVLC too.
        boolean cabac = config.high && !config.yuv444;
        StdVideoH264SequenceParameterSetVui vui = StdVideoH264SequenceParameterSetVui.calloc(stack)
            .video_format((byte) 5)
            .colour_primaries((byte) (config.bt601 ? 6 : 1))
            .transfer_characteristics((byte) config.transfer())
            .matrix_coefficients((byte) (config.bt601 ? 6 : 1))
            .num_units_in_tick(1)
            .time_scale(config.fps * 2)
            .max_num_reorder_frames((byte) 0)
            .max_dec_frame_buffering((byte) config.references);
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
            .max_num_ref_frames((byte) config.references)
            .pic_width_in_mbs_minus1(width / 16 - 1)
            .pic_height_in_map_units_minus1(height / 16 - 1)
            .frame_crop_right_offset((width - config.width) / unit)
            .frame_crop_bottom_offset((height - config.height) / unit)
            .pSequenceParameterSetVui(vui);
        s.flags()
            .direct_8x8_inference_flag(true)
            .frame_mbs_only_flag(true)
            .frame_cropping_flag(width != config.width || height != config.height)
            .vui_parameters_present_flag(true);
        StdVideoH264PictureParameterSet.Buffer pps = StdVideoH264PictureParameterSet.calloc(1, stack);
        pps.get(0)
            .num_ref_idx_l0_default_active_minus1((byte) (config.references - 1))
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
        return VkVideoEncodeH264SessionParametersCreateInfoKHR.calloc(stack)
            .sType$Default()
            .maxStdSPSCount(1)
            .maxStdPPSCount(1)
            .pParametersAddInfo(add)
            .pNext(next)
            .address();
    }

    @Override
    long headers(MemoryStack stack) {
        return VkVideoEncodeH264SessionParametersGetInfoKHR.calloc(stack)
            .sType$Default()
            .writeStdSPS(true)
            .writeStdPPS(true)
            .address();
    }

    /** When the last pictures are shown; frames nothing was encoded for leave a gap, for {@link SkipPicture}. */
    private final int[] order = new int[64];

    @Override
    void time(int number, long frame) {
        order[number & 63] = (int) (frame * 2 & 0xFFFF);
    }

    @Override
    long reference(MemoryStack stack, int number, boolean key) {
        StdVideoEncodeH264ReferenceInfo std = StdVideoEncodeH264ReferenceInfo.calloc(stack)
            .primary_pic_type(key ? STD_VIDEO_H264_PICTURE_TYPE_IDR : STD_VIDEO_H264_PICTURE_TYPE_P)
            .FrameNum(number & 0xFFFF)
            .PicOrderCnt(order[number & 63]);
        return VkVideoEncodeH264DpbSlotInfoKHR.calloc(stack)
            .sType$Default()
            .pStdReferenceInfo(std)
            .address();
    }

    @Override
    long rateLayer(MemoryStack stack) {
        return VkVideoEncodeH264RateControlLayerInfoKHR.calloc(stack)
            .sType$Default()
            .address();
    }

    @Override
    long rate(MemoryStack stack) {
        return VkVideoEncodeH264RateControlInfoKHR.calloc(stack)
            .sType$Default()
            .flags(VK_VIDEO_ENCODE_H264_RATE_CONTROL_REGULAR_GOP_BIT_KHR)
            .gopFrameCount(config.keyframeEvery)
            .idrPeriod(config.keyframeEvery)
            .temporalLayerCount(1)
            .address();
    }

    @Override
    long picture(MemoryStack stack, int number, boolean key, int keyCount, int setup, int[] references) {
        StdVideoEncodeH264PictureInfo std = StdVideoEncodeH264PictureInfo.calloc(stack)
            .idr_pic_id((short) keyCount)
            .primary_pic_type(key ? STD_VIDEO_H264_PICTURE_TYPE_IDR : STD_VIDEO_H264_PICTURE_TYPE_P)
            .frame_num(number & 0xFFFF)
            .PicOrderCnt(order[number & 63]);
        std.flags()
            .IdrPicFlag(key)
            .is_reference(true);
        StdVideoEncodeH264ReferenceListsInfo lists = StdVideoEncodeH264ReferenceListsInfo.calloc(stack);
        for (int i = 0; i < STD_VIDEO_H264_MAX_NUM_LIST_REF; i++) {
            lists.RefPicList0(i, (byte) 0xFF);
            lists.RefPicList1(i, (byte) 0xFF);
        }
        for (int i = 0; i < references.length; i++) lists.RefPicList0(i, (byte) references[i]);
        if (!key) lists.num_ref_idx_l0_active_minus1((byte) (references.length - 1));
        std.pRefLists(lists);
        StdVideoEncodeH264SliceHeader header = StdVideoEncodeH264SliceHeader.calloc(stack)
            .slice_type(key ? STD_VIDEO_H264_SLICE_TYPE_I : STD_VIDEO_H264_SLICE_TYPE_P);
        // Right after a key frame there are fewer pictures than the header promises.
        header.flags()
            .num_ref_idx_active_override_flag(!key && references.length != config.references);
        VkVideoEncodeH264NaluSliceInfoKHR.Buffer slice = VkVideoEncodeH264NaluSliceInfoKHR.calloc(1, stack);
        slice.get(0)
            .sType$Default()
            .constantQp(config.rate == VideoEncoder.Rate.CQP ? Math.min(maxQp, config.qp + config.saving) : 0)
            .pStdSliceHeader(header);
        return VkVideoEncodeH264PictureInfoKHR.calloc(stack)
            .sType$Default()
            .pNaluSliceEntries(slice)
            .pStdPictureInfo(std)
            .address();
    }
}
