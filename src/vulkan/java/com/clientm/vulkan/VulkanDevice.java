package com.clientm.vulkan;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRSurface.*;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.PointerBuffer;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDLVulkan;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.KHRPushDescriptor;
import org.lwjgl.vulkan.KHRSwapchain;
import org.lwjgl.vulkan.VK13;
import org.lwjgl.vulkan.VkApplicationInfo;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo;
import org.lwjgl.vulkan.VkCommandBufferBeginInfo;
import org.lwjgl.vulkan.VkCommandPoolCreateInfo;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkDeviceCreateInfo;
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo;
import org.lwjgl.vulkan.VkExtent2D;
import org.lwjgl.vulkan.VkFenceCreateInfo;
import org.lwjgl.vulkan.VkFormatProperties;
import org.lwjgl.vulkan.VkImageBlit;
import org.lwjgl.vulkan.VkInstance;
import org.lwjgl.vulkan.VkInstanceCreateInfo;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceProperties;
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan11Features;
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features;
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan13Features;
import org.lwjgl.vulkan.VkPresentInfoKHR;
import org.lwjgl.vulkan.VkQueue;
import org.lwjgl.vulkan.VkQueueFamilyProperties;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;
import org.lwjgl.vulkan.VkSubmitInfo;
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR;
import org.lwjgl.vulkan.VkSurfaceFormatKHR;
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR;

import me.eigenraven.lwjgl3ify.api.Lwjgl3Aware;

/**
 * The Vulkan device, the window's swapchain and the frame loop.
 *
 * One command buffer is recorded per game frame. Everything the game draws during the frame goes into it, in the
 * order the game asked for it. At the end of the frame the game's screen image (the "default framebuffer", which the
 * game draws into like OpenGL's back buffer) is copied to the window, turned the right way up, and shown.
 *
 * Two frames can be in flight: while the graphics card works on one, the game records the next. The CPU only waits
 * when it is two frames ahead.
 *
 * All images are kept in the GENERAL layout and work is ordered with full barriers. That costs a little against
 * perfectly tuned layouts, and keeps the OpenGL-style "use anything anywhere" rules simple and correct.
 */
@Lwjgl3Aware
final class VulkanDevice {

    private static final Logger LOG = LogManager.getLogger("ClientM/Vulkan");
    static final int FRAMES_IN_FLIGHT = framesInFlight();

    /**
     * Frames the CPU may record ahead of the graphics card (3: measured ~2% more fps and better 1% lows than 2 in
     * fights; CLIENTM_VK_FRAMES=1..4 for testing).
     */
    private static int framesInFlight() {
        try {
            String v = System.getenv("CLIENTM_VK_FRAMES");
            return v == null ? 3 : Math.max(1, Math.min(4, Integer.parseInt(v.trim())));
        } catch (NumberFormatException e) {
            return 3;
        }
    }

    private final long window;
    private VkInstance instance;
    private long surface;
    private VkPhysicalDevice gpu;
    private String gpuName = "unknown";
    private VkDevice device;
    private int queueFamily = -1;
    /** The video encoder MeClipse records with, or null. */
    private com.clientm.vulkan.meclipse.VideoEncoder.Support encoder;
    /** Waiting for the whole device must not overlap with MeClipse using its queue on its own thread. */
    static final Object DEVICE_LOCK = new Object();
    private VkQueue queue;
    /** Where MeClipse converts pictures while the game draws on, or null. */
    private VkQueue asideQueue;
    private long commandPool;
    private final VkPhysicalDeviceMemoryProperties memory = VkPhysicalDeviceMemoryProperties.calloc();
    private float maxAnisotropy = 1f;
    private int depthFormat = VK_FORMAT_D24_UNORM_S8_UINT;

    private long swapchain;
    private int swapWidth, swapHeight;
    private long[] swapImages = new long[0];
    /** Views and wrappers of the swapchain images, for drawing straight into them. */
    private long[] swapViews = new long[0];
    private VulkanImage[] swapTargets = new VulkanImage[0];
    private int swapFormat;
    /**
     * How long to wait for the window to hand out an image. Windows can stop handing them out (display switched
     * off, window hidden); the game then skips showing frames instead of freezing.
     */
    private static final long ACQUIRE_TIMEOUT_NS = 100_000_000L;
    private boolean copyLogged;
    /** Whether the window's images can also be sampled and copied from. */
    boolean windowReadable;

    int swapFormat() {
        return swapFormat;
    }

    /** How many of the window's images the present thread keeps ready for coming frames. */
    private static final int AHEAD = 2;

    /** An image of the window fetched ahead, and the signal for when it may be drawn into. */
    private static final class Fetched {

        final int index;
        final long ready;

        Fetched(int index, long ready) {
            this.index = index;
            this.ready = ready;
        }
    }

    private final java.util.concurrent.ConcurrentLinkedQueue<Fetched> fetched = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** Signals not in use, for fetching images. */
    private final java.util.concurrent.ConcurrentLinkedQueue<Long> freeSignals = new java.util.concurrent.ConcurrentLinkedQueue<>();
    /** Set once frames are drawn straight into the window's images. */
    private volatile boolean fetchAhead;

    /**
     * On the present thread, after showing a frame: fetches the window's images for coming frames. Drawing straight
     * into the window needs the image at the start of a frame, and asking for it there meant waiting for the
     * previous frame to be presented first (about 140 us, as both use the same swapchain).
     */
    private void fetchAhead(long chain) {
        if (!fetchAhead || needsRebuild || presentMode == VK_PRESENT_MODE_FIFO_KHR) return;
        try (MemoryStack stack = stackPush()) {
            IntBuffer pIndex = stack.mallocInt(1);
            while (fetched.size() < AHEAD) {
                Long signal = freeSignals.poll();
                if (signal == null) return;
                int result = vkAcquireNextImageKHR(device, chain, 1_000_000L, signal, VK_NULL_HANDLE, pIndex);
                if (result != VK_SUCCESS && result != VK_SUBOPTIMAL_KHR) {
                    freeSignals.add(signal);
                    if (result != VK_TIMEOUT && result != VK_NOT_READY) needsRebuild = true;
                    return;
                }
                fetched.add(new Fetched(pIndex.get(0), signal));
            }
        }
    }

    /** An image fetched ahead for the current frame, or -1. */
    private int takeFetched() {
        Fetched f = fetched.poll();
        if (f == null) return -1;
        // The slot's previous frame has finished, so its signal is free again.
        freeSignals.add(imageReady[slot]);
        imageReady[slot] = f.ready;
        return f.index;
    }

    /** The swapchain was replaced (the graphics card is idle): images fetched from the old one are of no use. */
    private void dropFetched() {
        for (Fetched f; (f = fetched.poll()) != null;) {
            vkDestroySemaphore(device, f.ready, null);
            addSignal();
        }
    }

    private void addSignal() {
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            check(
                vkCreateSemaphore(
                    device,
                    VkSemaphoreCreateInfo.calloc(stack)
                        .sType$Default(),
                    null,
                    handle),
                "create a semaphore");
            freeSignals.add(handle.get(0));
        }
    }

    /** The frame whose swapchain image was acquired early, and that image (-1: acquiring failed). */
    private long acquiredFrame = -1;
    private int acquiredIndex = -1;
    /** The frame whose image-ready signal was already waited for by a mid-frame submit. */
    private long acquireWaitedFrame = -1;
    private int presentMode;
    private volatile boolean needsRebuild;

    private final VkCommandBuffer[] commands = new VkCommandBuffer[FRAMES_IN_FLIGHT];
    private final long[] imageReady = new long[FRAMES_IN_FLIGHT];
    private final long[] frameDone = new long[FRAMES_IN_FLIGHT];
    private final long[] slotFrame = new long[FRAMES_IN_FLIGHT];
    private long[] renderDone = new long[0];
    @SuppressWarnings("unchecked")
    private final List<Runnable>[] deferred = new List[FRAMES_IN_FLIGHT];
    private long frameNumber = 1;
    private long completedFrame;
    private int slot;
    private boolean recording;

    /**
     * Bumped whenever a fresh command buffer starts recording (a new frame, or after a mid-frame flush). State the
     * renderer remembers having set (bound pipeline, dynamic state, vertex buffers, descriptors) is only valid within
     * one epoch.
     */
    int epoch;

    /** Called just before a frame is submitted, so open drawing work can be closed. */
    Runnable beforeSubmit = () -> {};

    /** Frees everything the renderer made, at shutdown, while the device still exists. */
    Runnable beforeDestroy = () -> {};

    private GpuTimer timer;
    /**
     * GPU time per part of the frame (CLIENTM_VK_GPU_TIMER); kept apart from CLIENTM_VK_STATS, whose CPU timings
     * the timer's queries would distort.
     */
    private static final boolean GPU_TIMER = System.getenv("CLIENTM_VK_GPU_TIMER") != null;

    /** Development aid: marks a point in the frame for the GPU timer (CLIENTM_VK_GPU_TIMER). */
    void stamp(String label) {
        if (timer != null && recording) timer.stamp(commands[slot], slot, label);
    }

    VulkanDevice(long window) {
        this.window = window;
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) deferred[i] = new ArrayList<>();
    }

    String gpuName() {
        return gpuName;
    }

    VkDevice vk() {
        return device;
    }

    VkPhysicalDevice physicalDevice() {
        return gpu;
    }

    int queueFamily() {
        return queueFamily;
    }

    com.clientm.vulkan.meclipse.VideoEncoder.Support encoder() {
        return encoder;
    }

    private void waitIdle() {
        synchronized (DEVICE_LOCK) {
            vkDeviceWaitIdle(device);
        }
    }

    float maxAnisotropy() {
        return maxAnisotropy;
    }

    int depthFormat() {
        return depthFormat;
    }

    // ------------------------------------------------------------------ setup

    void create() {
        try (MemoryStack stack = stackPush()) {
            createInstance(stack);
            LongBuffer pSurface = stack.mallocLong(1);
            if (!SDLVulkan.SDL_Vulkan_CreateSurface(window, instance, null, pSurface)) {
                throw new IllegalStateException("SDL could not create a Vulkan surface for the window");
            }
            surface = pSurface.get(0);
            pickGpu(stack);
            createDevice(stack);
            createCommands(stack);
        }
        vkGetPhysicalDeviceMemoryProperties(gpu, memory);
        createPipelineCache();
        createSwapchain();
        LOG.info(
            "Vulkan ready on {}: {}x{}, {} swapchain images, present mode {}",
            gpuName,
            swapWidth,
            swapHeight,
            swapImages.length,
            presentModeName(presentMode));
    }

    private void createInstance(MemoryStack stack) {
        PointerBuffer sdlExtensions = SDLVulkan.SDL_Vulkan_GetInstanceExtensions();
        if (sdlExtensions == null) throw new IllegalStateException("SDL reports no Vulkan support for this window");
        PointerBuffer extensions = stack.mallocPointer(sdlExtensions.remaining());
        for (int i = 0; i < sdlExtensions.remaining(); i++)
            extensions.put(i, sdlExtensions.get(sdlExtensions.position() + i));
        VkApplicationInfo app = VkApplicationInfo.calloc(stack)
            .sType$Default()
            .pApplicationName(stack.UTF8("ClientM"))
            .pEngineName(stack.UTF8("ClientM Vulkan"))
            .apiVersion(VK13.VK_API_VERSION_1_3);
        boolean validate = Validation.requested();
        if (validate) {
            PointerBuffer more = stack.mallocPointer(extensions.remaining() + 1);
            for (int i = 0; i < extensions.remaining(); i++) more.put(i, extensions.get(i));
            more.put(
                extensions.remaining(),
                stack.UTF8(org.lwjgl.vulkan.EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME));
            extensions = more;
        }
        VkInstanceCreateInfo info = VkInstanceCreateInfo.calloc(stack)
            .sType$Default()
            .pApplicationInfo(app)
            .ppEnabledExtensionNames(extensions);
        if (validate) info.ppEnabledLayerNames(stack.pointers(stack.UTF8("VK_LAYER_KHRONOS_validation")));
        PointerBuffer pInstance = stack.mallocPointer(1);
        check(vkCreateInstance(info, null, pInstance), "create the Vulkan instance");
        instance = new VkInstance(pInstance.get(0), info);
        if (validate) Validation.attach(instance);
    }

    private void pickGpu(MemoryStack stack) {
        IntBuffer count = stack.mallocInt(1);
        check(vkEnumeratePhysicalDevices(instance, count, null), "list graphics cards");
        PointerBuffer handles = stack.mallocPointer(count.get(0));
        check(vkEnumeratePhysicalDevices(instance, count, handles), "list graphics cards");
        VkPhysicalDevice fallback = null;
        int fallbackFamily = -1;
        String fallbackName = null;
        for (int i = 0; i < count.get(0); i++) {
            VkPhysicalDevice candidate = new VkPhysicalDevice(handles.get(i), instance);
            VkPhysicalDeviceProperties props = VkPhysicalDeviceProperties.calloc(stack);
            vkGetPhysicalDeviceProperties(candidate, props);
            if (VK_API_VERSION_MAJOR(props.apiVersion()) < 1 || VK_API_VERSION_MINOR(props.apiVersion()) < 3) continue;
            int family = graphicsAndPresentFamily(candidate, stack);
            if (family < 0) continue;
            if (props.deviceType() == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU) {
                gpu = candidate;
                queueFamily = family;
                gpuName = props.deviceNameString();
                maxAnisotropy = props.limits()
                    .maxSamplerAnisotropy();
                return;
            }
            if (fallback == null) {
                fallback = candidate;
                fallbackFamily = family;
                fallbackName = props.deviceNameString();
                maxAnisotropy = props.limits()
                    .maxSamplerAnisotropy();
            }
        }
        if (fallback == null) throw new IllegalStateException("No graphics card with Vulkan 1.3 can show this window");
        gpu = fallback;
        queueFamily = fallbackFamily;
        gpuName = fallbackName;
    }

    private int graphicsAndPresentFamily(VkPhysicalDevice candidate, MemoryStack stack) {
        IntBuffer count = stack.mallocInt(1);
        vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, null);
        VkQueueFamilyProperties.Buffer families = VkQueueFamilyProperties.malloc(count.get(0), stack);
        vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, families);
        IntBuffer supported = stack.mallocInt(1);
        for (int i = 0; i < count.get(0); i++) {
            if ((families.get(i)
                .queueFlags() & VK_QUEUE_GRAPHICS_BIT) == 0) continue;
            vkGetPhysicalDeviceSurfaceSupportKHR(candidate, i, surface, supported);
            if (supported.get(0) == VK_TRUE) return i;
        }
        return -1;
    }

    private void createDevice(MemoryStack stack) {
        try {
            encoder = com.clientm.vulkan.meclipse.VideoEncoder.find(gpu);
        } catch (Throwable t) {
            LOG.warn("Could not look for a video encoder", t);
        }
        if (encoder != null) try {
            openDevice(stack);
            return;
        } catch (Throwable t) {
            LOG.warn("The graphics card could not be opened with its video encoder; recording is not available", t);
            encoder = null;
        }
        openDevice(stack);
    }

    private void openDevice(MemoryStack stack) {
        boolean video = encoder != null;
        java.util.List<Integer> families = new ArrayList<>();
        families.add(queueFamily);
        if (video) families.add(encoder.family);
        if (video && encoder.copyFamily >= 0) families.add(encoder.copyFamily);
        if (video && encoder.computeFamily >= 0) families.add(encoder.computeFamily);
        VkDeviceQueueCreateInfo.Buffer queues = VkDeviceQueueCreateInfo.calloc(families.size(), stack);
        for (int i = 0; i < families.size(); i++) queues.get(i)
            .sType$Default()
            .queueFamilyIndex(families.get(i))
            .pQueuePriorities(stack.floats(1.0f));
        String[] more = video ? encoder.extensions() : new String[0];
        PointerBuffer extensions = stack.mallocPointer(2 + more.length);
        extensions.put(stack.UTF8(VK_KHR_SWAPCHAIN_EXTENSION_NAME))
            .put(stack.UTF8(KHRPushDescriptor.VK_KHR_PUSH_DESCRIPTOR_EXTENSION_NAME));
        for (String name : more) extensions.put(stack.UTF8(name));
        extensions.flip();

        VkPhysicalDeviceFeatures supported = VkPhysicalDeviceFeatures.calloc(stack);
        vkGetPhysicalDeviceFeatures(gpu, supported);
        VkPhysicalDeviceFeatures features = VkPhysicalDeviceFeatures.calloc(stack)
            .samplerAnisotropy(supported.samplerAnisotropy())
            .fillModeNonSolid(supported.fillModeNonSolid())
            .wideLines(supported.wideLines())
            .independentBlend(supported.independentBlend())
            .multiDrawIndirect(supported.multiDrawIndirect())
            .drawIndirectFirstInstance(supported.drawIndirectFirstInstance())
            .depthClamp(supported.depthClamp())
            .shaderClipDistance(supported.shaderClipDistance())
            .logicOp(supported.logicOp());
        VkPhysicalDeviceVulkan13Features v13 = VkPhysicalDeviceVulkan13Features.calloc(stack)
            .sType$Default()
            .dynamicRendering(true)
            .synchronization2(true);
        VkPhysicalDeviceVulkan12Features v12 = VkPhysicalDeviceVulkan12Features.calloc(stack)
            .sType$Default()
            .drawIndirectCount(true)
            .timelineSemaphore(true)
            .pNext(v13.address());
        VkPhysicalDeviceVulkan11Features v11 = VkPhysicalDeviceVulkan11Features.calloc(stack)
            .sType$Default()
            .shaderDrawParameters(true)
            .pNext(v12.address());
        if (video && encoder.codecs.contains(com.clientm.vulkan.meclipse.VideoEncoder.Codec.AV1)) v13.pNext(
            org.lwjgl.vulkan.VkPhysicalDeviceVideoEncodeAV1FeaturesKHR.calloc(stack)
                .sType$Default()
                .videoEncodeAV1(true)
                .address());

        VkDeviceCreateInfo info = VkDeviceCreateInfo.calloc(stack)
            .sType$Default()
            .pNext(v11.address())
            .pQueueCreateInfos(queues)
            .pEnabledFeatures(features)
            .ppEnabledExtensionNames(extensions);
        PointerBuffer pDevice = stack.mallocPointer(1);
        check(vkCreateDevice(gpu, info, null, pDevice), "open the graphics card");
        device = new VkDevice(pDevice.get(0), gpu, info);
        PointerBuffer pQueue = stack.mallocPointer(1);
        vkGetDeviceQueue(device, queueFamily, 0, pQueue);
        queue = new VkQueue(pQueue.get(0), device);
        asideQueue = null;
        if (video && encoder.computeFamily >= 0) {
            vkGetDeviceQueue(device, encoder.computeFamily, 0, pQueue);
            asideQueue = new VkQueue(pQueue.get(0), device);
        }

        VkFormatProperties fp = VkFormatProperties.calloc(stack);
        vkGetPhysicalDeviceFormatProperties(gpu, VK_FORMAT_D24_UNORM_S8_UINT, fp);
        if ((fp.optimalTilingFeatures() & VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT) == 0) {
            depthFormat = VK_FORMAT_D32_SFLOAT_S8_UINT;
        }
    }

    private void createCommands(MemoryStack stack) {
        VkCommandPoolCreateInfo pool = VkCommandPoolCreateInfo.calloc(stack)
            .sType$Default()
            .flags(VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT)
            .queueFamilyIndex(queueFamily);
        LongBuffer handle = stack.mallocLong(1);
        check(vkCreateCommandPool(device, pool, null, handle), "create a command pool");
        commandPool = handle.get(0);
        VkCommandBufferAllocateInfo alloc = VkCommandBufferAllocateInfo.calloc(stack)
            .sType$Default()
            .commandPool(commandPool)
            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
            .commandBufferCount(FRAMES_IN_FLIGHT);
        PointerBuffer pCommands = stack.mallocPointer(FRAMES_IN_FLIGHT);
        check(vkAllocateCommandBuffers(device, alloc, pCommands), "allocate command buffers");
        VkSemaphoreCreateInfo semaphore = VkSemaphoreCreateInfo.calloc(stack)
            .sType$Default();
        VkFenceCreateInfo fence = VkFenceCreateInfo.calloc(stack)
            .sType$Default()
            .flags(VK_FENCE_CREATE_SIGNALED_BIT);
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
            commands[i] = new VkCommandBuffer(pCommands.get(i), device);
            check(vkCreateSemaphore(device, semaphore, null, handle), "create a semaphore");
            imageReady[i] = handle.get(0);
            check(vkCreateFence(device, fence, null, handle), "create a fence");
            frameDone[i] = handle.get(0);
        }
        for (int i = 0; i < AHEAD; i++) addSignal();
    }

    private void createSwapchain() {
        try (MemoryStack stack = stackPush()) {
            VkSurfaceCapabilitiesKHR caps = VkSurfaceCapabilitiesKHR.calloc(stack);
            check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(gpu, surface, caps), "read the window surface");
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1);
            SDLVideo.SDL_GetWindowSizeInPixels(window, w, h);
            int ew, eh;
            if (caps.currentExtent()
                .width() != 0xFFFFFFFF) {
                ew = caps.currentExtent()
                    .width();
                eh = caps.currentExtent()
                    .height();
            } else {
                ew = clamp(
                    w.get(0),
                    caps.minImageExtent()
                        .width(),
                    caps.maxImageExtent()
                        .width());
                eh = clamp(
                    h.get(0),
                    caps.minImageExtent()
                        .height(),
                    caps.maxImageExtent()
                        .height());
            }
            if (ew == 0 || eh == 0) {
                needsRebuild = true;
                return;
            }
            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, count, null);
            VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(count.get(0), stack);
            vkGetPhysicalDeviceSurfaceFormatsKHR(gpu, surface, count, formats);
            int chosen = formats.get(0)
                .format();
            int colorSpace = formats.get(0)
                .colorSpace();
            // RGBA first: the same layout as the game's images, so showing a frame is a plain copy. BGRA otherwise.
            int best = -1;
            for (int i = 0; i < count.get(0); i++) {
                int f = formats.get(i)
                    .format();
                int rank = f == VK_FORMAT_R8G8B8A8_UNORM ? 2 : f == VK_FORMAT_B8G8R8A8_UNORM ? 1 : 0;
                if (rank > best) {
                    best = rank;
                    chosen = f;
                    colorSpace = formats.get(i)
                        .colorSpace();
                }
            }
            presentMode = choosePresentMode(stack);
            // Without VSync, images are fetched ahead (see fetchAhead), which takes a couple more of them.
            int imageCount = caps.minImageCount() + (presentMode == VK_PRESENT_MODE_FIFO_KHR ? 1 : 1 + AHEAD);
            if (caps.maxImageCount() > 0) imageCount = Math.min(imageCount, caps.maxImageCount());
            long old = swapchain;
            // Sampling and copying from the window's image are needed when it stands in for the game's framebuffer
            // (VulkanRenderer.drawIntoWindow), for screenshots and effects that read the picture.
            int wanted = VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
            windowReadable = (caps.supportedUsageFlags() & wanted) == wanted;
            int swapUsage = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
                | (windowReadable ? wanted : 0);
            VkSwapchainCreateInfoKHR info = VkSwapchainCreateInfoKHR.calloc(stack)
                .sType$Default()
                .surface(surface)
                .minImageCount(imageCount)
                .imageFormat(chosen)
                .imageColorSpace(colorSpace)
                .imageExtent(
                    VkExtent2D.calloc(stack)
                        .set(ew, eh))
                .imageArrayLayers(1)
                .imageUsage(swapUsage)
                .imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                .preTransform(caps.currentTransform())
                .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                .presentMode(presentMode)
                .clipped(true)
                .oldSwapchain(old);
            // MeClipse reads the finished picture on its own queue.
            if (asideQueue != null) info.imageSharingMode(VK_SHARING_MODE_CONCURRENT)
                .queueFamilyIndexCount(2)
                .pQueueFamilyIndices(stack.ints(queueFamily, encoder.computeFamily));
            LongBuffer pSwapchain = stack.mallocLong(1);
            check(vkCreateSwapchainKHR(device, info, null, pSwapchain), "create the swapchain");
            swapchain = pSwapchain.get(0);
            dropFetched();
            if (old != VK_NULL_HANDLE) vkDestroySwapchainKHR(device, old, null);
            vkGetSwapchainImagesKHR(device, swapchain, count, null);
            LongBuffer pImages = stack.mallocLong(count.get(0));
            vkGetSwapchainImagesKHR(device, swapchain, count, pImages);
            swapImages = new long[count.get(0)];
            for (int i = 0; i < swapImages.length; i++) swapImages[i] = pImages.get(i);
            for (long v : swapViews) vkDestroyImageView(device, v, null);
            swapViews = new long[swapImages.length];
            swapTargets = new VulkanImage[swapImages.length];
            swapFormat = chosen;
            for (int i = 0; i < swapImages.length; i++) {
                org.lwjgl.vulkan.VkImageViewCreateInfo view = org.lwjgl.vulkan.VkImageViewCreateInfo.calloc(stack)
                    .sType$Default()
                    .image(swapImages[i])
                    .viewType(VK_IMAGE_VIEW_TYPE_2D)
                    .format(chosen)
                    .subresourceRange(
                        r -> r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                            .levelCount(1)
                            .layerCount(1));
                LongBuffer pView = stack.mallocLong(1);
                check(vkCreateImageView(device, view, null, pView), "create a swapchain image view");
                swapViews[i] = pView.get(0);
                swapTargets[i] = new VulkanImage(swapImages[i], swapViews[i], ew, eh, chosen);
            }
            for (long s : renderDone) vkDestroySemaphore(device, s, null);
            renderDone = new long[swapImages.length];
            LongBuffer handle = stack.mallocLong(1);
            for (int i = 0; i < swapImages.length; i++) {
                check(
                    vkCreateSemaphore(
                        device,
                        VkSemaphoreCreateInfo.calloc(stack)
                            .sType$Default(),
                        null,
                        handle),
                    "create a semaphore");
                renderDone[i] = handle.get(0);
            }
            swapWidth = ew;
            swapHeight = eh;
            needsRebuild = false;
        }
    }

    /** The in-game VSync setting: {@link #VSYNC_OFF}, {@link #VSYNC_ON} or {@link #VSYNC_MAILBOX}. */
    /** With VSync: start a frame only once the previous one finished (CLIENTM_VK_VSYNC_QUEUE=1 lets frames queue). */
    private static final boolean LOW_LATENCY_VSYNC = !"1".equals(System.getenv("CLIENTM_VK_VSYNC_QUEUE"));

    static final int VSYNC_OFF = 0, VSYNC_ON = 1, VSYNC_MAILBOX = 2;

    private static volatile int vsync = VSYNC_OFF;
    private static volatile VulkanDevice current;
    private volatile boolean immediateSupported = true, mailboxSupported = true;

    /** Applies the VSync setting (the swapchain is rebuilt on the next frame); returns the mode that will be used. */
    static int setVSync(int wanted) {
        vsync = wanted;
        VulkanDevice d = current;
        if (d != null) d.needsRebuild = true;
        return effectiveVSync(d, wanted);
    }

    private static int effectiveVSync(VulkanDevice d, int wanted) {
        if (d == null) return wanted;
        if (wanted == VSYNC_OFF)
            return d.immediateSupported ? VSYNC_OFF : d.mailboxSupported ? VSYNC_MAILBOX : VSYNC_ON;
        if (wanted == VSYNC_MAILBOX) return d.mailboxSupported ? VSYNC_MAILBOX : VSYNC_ON;
        return VSYNC_ON;
    }

    private int choosePresentMode(MemoryStack stack) {
        IntBuffer count = stack.mallocInt(1);
        vkGetPhysicalDeviceSurfacePresentModesKHR(gpu, surface, count, null);
        IntBuffer modes = stack.mallocInt(count.get(0));
        vkGetPhysicalDeviceSurfacePresentModesKHR(gpu, surface, count, modes);
        boolean mailbox = false, immediate = false;
        for (int i = 0; i < count.get(0); i++) {
            if (modes.get(i) == VK_PRESENT_MODE_IMMEDIATE_KHR) immediate = true;
            if (modes.get(i) == VK_PRESENT_MODE_MAILBOX_KHR) mailbox = true;
        }
        immediateSupported = immediate;
        mailboxSupported = mailbox;
        current = this;
        switch (effectiveVSync(this, vsync)) {
            case VSYNC_OFF:
                return VK_PRESENT_MODE_IMMEDIATE_KHR;
            case VSYNC_MAILBOX:
                return VK_PRESENT_MODE_MAILBOX_KHR;
            default:
                return VK_PRESENT_MODE_FIFO_KHR; // always supported
        }
    }

    /** The window's size in pixels, which the game's screen image follows. */
    private final int[] pixels = new int[2];
    private long pixelsFrame = -1;

    /** The window's size in pixels, asked of SDL once per frame (it is asked for many times a frame). */
    int[] windowPixels() {
        if (pixelsFrame == frameNumber) return pixels;
        try (MemoryStack stack = stackPush()) {
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1);
            SDLVideo.SDL_GetWindowSizeInPixels(window, w, h);
            pixels[0] = Math.max(1, w.get(0));
            pixels[1] = Math.max(1, h.get(0));
        }
        pixelsFrame = frameNumber;
        return pixels;
    }

    void windowChanged() {
        needsRebuild = true;
    }

    // ------------------------------------------------------------------ memory

    int memoryType(int typeBits, int wanted, int fallback) {
        for (int pass = 0; pass < 2; pass++) {
            int props = pass == 0 ? wanted : fallback;
            for (int i = 0; i < memory.memoryTypeCount(); i++) {
                if ((typeBits & (1 << i)) != 0 && (memory.memoryTypes(i)
                    .propertyFlags() & props) == props) return i;
            }
        }
        throw new IllegalStateException("No suitable graphics memory");
    }

    // ------------------------------------------------------------------ frames

    /** The command buffer of the frame being recorded; starts the frame if needed. */
    VkCommandBuffer cmd() {
        if (device == null) throw new IllegalStateException("The Vulkan renderer has shut down");
        if (!recording) beginFrame();
        return commands[slot];
    }

    /** The number of the frame being recorded (or about to be). Frames count up from 1. */
    long currentFrame() {
        return frameNumber;
    }

    /** True once the graphics card has finished every frame up to and including this one. */
    boolean isDone(long frame) {
        if (frame <= completedFrame) return true;
        if (frame > submittedFrame) return false;
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
            if (slotFrame[i] == frame && slotFrame[i] < frameNumber
                && vkGetFenceStatus(device, frameDone[i]) == VK_SUCCESS) {
                completedFrame = Math.max(completedFrame, frame);
                return true;
            }
        }
        return false;
    }

    /** Waits until the given frame is done on the graphics card. A frame not yet submitted cannot be waited for. */
    void waitFor(long frame) {
        if (frame >= frameNumber) return;
        if (frame > submittedFrame) drainSubmits();
        for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
            if (slotFrame[i] == frame) {
                vkWaitForFences(device, frameDone[i], true, Long.MAX_VALUE);
                completedFrame = Math.max(completedFrame, frame);
            }
        }
    }

    /**
     * Submits the commands recorded so far in this frame and waits for the graphics card to finish them, then
     * continues recording the same frame. For the rare reads that need GPU results at once.
     */
    void flushAndWait() {
        if (!recording) return;
        drainSubmits();
        if (Stats.ON) Stats.fFlushes++;
        beforeSubmit.run();
        VkCommandBuffer cmd = commands[slot];
        vkEndCommandBuffer(cmd);
        try (MemoryStack stack = stackPush()) {
            vkResetFences(device, frameDone[slot]);
            VkSubmitInfo submit = VkSubmitInfo.calloc(stack)
                .sType$Default()
                .pCommandBuffers(stack.pointers(cmd));
            if (acquiredFrame == frameNumber && acquiredIndex >= 0 && acquireWaitedFrame != frameNumber) {
                // This work may already touch the window's image: it has to wait for the image to be ready.
                submit.waitSemaphoreCount(1)
                    .pWaitSemaphores(stack.longs(imageReady[slot]))
                    .pWaitDstStageMask(stack.ints(VK_PIPELINE_STAGE_ALL_COMMANDS_BIT));
                acquireWaitedFrame = frameNumber;
            }
            synchronized (queueLock) {
                check(vkQueueSubmit(queue, submit, frameDone[slot]), "submit work");
            }
            vkWaitForFences(device, frameDone[slot], true, Long.MAX_VALUE);
            vkResetCommandBuffer(cmd, 0);
            vkBeginCommandBuffer(
                cmd,
                VkCommandBufferBeginInfo.calloc(stack)
                    .sType$Default()
                    .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT));
        }
        epoch++;
        if (timer != null) timer.begin(cmd, slot);
    }

    /**
     * The window's image for this frame, acquired now so the game's screen can be drawn straight into it (no copy
     * at the end of the frame). Its rows run top-down, so drawing into it is flipped (see VulkanRenderer). Null when
     * the window has no image to give (minimised, or being resized): the screen is then drawn into an image of its
     * own as before.
     */
    VulkanImage acquireTarget() {
        if (DIRECT_OFF) return null;
        // With VSync the next image may not be free until the next refresh: it is fetched at the end of the frame.
        if (presentMode == VK_PRESENT_MODE_FIFO_KHR) return null;
        VkCommandBuffer cmd = cmd();
        if (acquiredFrame == frameNumber) return acquiredIndex >= 0 ? swapTargets[acquiredIndex] : null;
        acquiredFrame = frameNumber;
        acquiredIndex = -1;
        if (needsRebuild) {
            drainSubmits();
            waitIdle();
            createSwapchain();
            if (needsRebuild) return null;
        }
        fetchAhead = true;
        acquiredIndex = takeFetched();
        if (acquiredIndex < 0) {
            drainSubmits(); // the submit thread presents to the same swapchain: never use it at the same time
            acquiredIndex = takeFetched();
        }
        if (acquiredIndex < 0) try (MemoryStack stack = stackPush()) {
            IntBuffer pIndex = stack.mallocInt(1);
            long t0 = Stats.ON ? System.nanoTime() : 0;
            int acquired = vkAcquireNextImageKHR(
                device,
                swapchain,
                ACQUIRE_TIMEOUT_NS,
                imageReady[slot],
                VK_NULL_HANDLE,
                pIndex);
            if (Stats.ON) Stats.fAcquireNs += System.nanoTime() - t0;
            if (acquired != VK_SUCCESS && acquired != VK_SUBOPTIMAL_KHR) {
                if (acquired != VK_TIMEOUT && acquired != VK_NOT_READY) needsRebuild = true;
                return null;
            }
            acquiredIndex = pIndex.get(0);
        }
        Barriers.image(
            cmd,
            swapImages[acquiredIndex],
            VK_IMAGE_ASPECT_COLOR_BIT,
            VK_IMAGE_LAYOUT_UNDEFINED,
            VK_IMAGE_LAYOUT_GENERAL);
        return swapTargets[acquiredIndex];
    }

    /** The window image the screen is being drawn into this frame, if any. */
    VulkanImage directTarget() {
        return acquiredFrame == frameNumber && acquiredIndex >= 0 ? swapTargets[acquiredIndex] : null;
    }

    /**
     * Drawing straight into the window's image saves copying the whole screen at the end of every frame (about 60 us
     * of graphics card time at 1080p). Fight benchmark: 2730 to 2978 FPS, same 1% lows (2026-12-11, four alternating
     * runs). CLIENTM_VK_DIRECT=0 turns it off.
     */
    static final boolean DIRECT_OFF = "0".equals(System.getenv("CLIENTM_VK_DIRECT"));

    // ------------------------------------------------------------------ the submit thread

    private Thread gameThread;
    private final Object queueLock = new Object();
    /** The last frame the submit thread has submitted; a later frame's fence must not be touched yet. */
    private volatile long submittedFrame;
    private final java.util.concurrent.atomic.AtomicInteger pendingSubmits = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.ExecutorService submitter = java.util.concurrent.Executors
        .newSingleThreadExecutor(r -> {
            Thread t = new Thread(() -> {
                GameCores.keepThisThread();
                r.run();
            }, "ClientM Vulkan present");
            t.setDaemon(true);
            t.setPriority(Thread.MAX_PRIORITY);
            return t;
        });

    private void submitAsync(Runnable work) {
        pendingSubmits.incrementAndGet();
        submitter.execute(() -> {
            try {
                synchronized (queueLock) {
                    work.run();
                }
            } catch (Throwable t) {
                LOG.error("Submitting a frame failed", t);
            } finally {
                pendingSubmits.decrementAndGet();
            }
        });
    }

    /** Waits until every frame handed to the submit thread has been submitted (not finished on the GPU). */
    void drainSubmits() {
        if (pendingSubmits.get() == 0) return;
        // The submit thread is nearly always done or about to be: spin for it. Parking on Windows sleeps for far
        // longer than asked (often a whole millisecond), which cost a stall of that size on the frames that waited.
        long giveUp = System.nanoTime() + 200_000;
        while (pendingSubmits.get() > 0) {
            if (System.nanoTime() < giveUp) Thread.yield();
            else java.util.concurrent.locks.LockSupport.parkNanos(20_000);
        }
    }

    /** Runs the action once the graphics card can no longer be using what the current frame used. */
    void later(Runnable action) {
        if (device == null) return; // shut down: everything is already gone
        if (!recording) beginFrame();
        deferred[slot].add(action);
    }

    /**
     * Total time the game has waited for the graphics card to finish an earlier frame, in nanoseconds. A large share
     * of the frame means the graphics card, not the CPU, is what limits the frame rate.
     */
    static volatile long gpuWaitNs;

    /**
     * While OBS is open ("Make room for OBS", set through VulkanGate): frames the CPU may record ahead of the graphics
     * card, in place of {@link #FRAMES_IN_FLIGHT}. Fewer queued frames let OBS's own work reach the graphics card
     * sooner. CLIENTM_OBS_VK_FRAMES=1..4 for testing.
     */
    static volatile boolean obsRoom;

    private static final int OBS_FRAMES = obsFrames();

    private static int obsFrames() {
        try {
            String v = System.getenv("CLIENTM_OBS_VK_FRAMES");
            return v == null ? 2 : Math.max(1, Math.min(4, Integer.parseInt(v.trim())));
        } catch (NumberFormatException e) {
            return 2;
        }
    }

    private void beginFrame() {
        long tb = Stats.ON ? System.nanoTime() : 0;
        beginFrameTimed();
        if (Stats.ON) Stats.beginFrameNs += System.nanoTime() - tb;
    }

    private void beginFrameTimed() {
        if (presentMode == VK_PRESENT_MODE_FIFO_KHR && LOW_LATENCY_VSYNC && frameNumber > 0) {
            // With VSync the graphics card waits for the screen, so queued frames would only add input lag: start a
            // frame (and read the mouse for it) only once the one before it has finished.
            int prev = (int) ((frameNumber - 1) % FRAMES_IN_FLIGHT);
            if (slotFrame[prev] > submittedFrame) drainSubmits();
            vkWaitForFences(device, frameDone[prev], true, Long.MAX_VALUE);
        } else if (obsRoom && OBS_FRAMES < FRAMES_IN_FLIGHT && frameNumber >= OBS_FRAMES) {
            // Making room for OBS: wait for the frame OBS_FRAMES back, not FRAMES_IN_FLIGHT back. Its slot has not
            // been reused yet, so its fence still stands for that frame.
            int older = (int) ((frameNumber - OBS_FRAMES) % FRAMES_IN_FLIGHT);
            if (slotFrame[older] > submittedFrame) drainSubmits();
            long t0 = System.nanoTime();
            vkWaitForFences(device, frameDone[older], true, Long.MAX_VALUE);
            gpuWaitNs += System.nanoTime() - t0;
        }
        slot = (int) (frameNumber % FRAMES_IN_FLIGHT);
        if (slotFrame[slot] > submittedFrame) drainSubmits();
        long t0 = System.nanoTime();
        vkWaitForFences(device, frameDone[slot], true, Long.MAX_VALUE);
        long waited = System.nanoTime() - t0;
        if (Stats.ON) Stats.fFenceNs += waited;
        gpuWaitNs += waited;
        completedFrame = Math.max(completedFrame, slotFrame[slot]);
        List<Runnable> work = deferred[slot];
        if (!work.isEmpty()) {
            Runnable[] copy = work.toArray(new Runnable[0]);
            work.clear();
            for (Runnable r : copy) r.run();
        }
        slotFrame[slot] = frameNumber;
        // No vkResetCommandBuffer: the pool allows resetting single buffers, so beginning one resets it already.
        try (MemoryStack stack = stackPush()) {
            vkBeginCommandBuffer(
                commands[slot],
                VkCommandBufferBeginInfo.calloc(stack)
                    .sType$Default()
                    .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT));
        }
        recording = true;
        epoch++;
        if (GPU_TIMER) {
            if (timer == null) timer = new GpuTimer(this, gpu, FRAMES_IN_FLIGHT);
            timer.begin(commands[slot], slot);
            timer.stamp(commands[slot], slot, "frame start");
        }
    }

    /**
     * Ends the frame: the game's screen image is copied to the window (flipped, since OpenGL keeps row 0 at the
     * bottom), the frame is submitted and shown.
     */
    void endFrame(VulkanImage screen) {
        if (gameThread != Thread.currentThread()) {
            gameThread = Thread.currentThread();
            GameCores.keepThisThread();
        }
        VkCommandBuffer cmd = cmd();
        try {
            beforeSubmit.run();
            int index = -1;
            int f = slot;
            try (MemoryStack stack = stackPush()) {
                boolean direct = acquiredFrame == frameNumber && acquiredIndex >= 0;
                boolean triedEarly = acquiredFrame == frameNumber;
                if (direct) index = acquiredIndex;
                if (!triedEarly && needsRebuild) {
                    drainSubmits();
                    waitIdle();
                    createSwapchain();
                }
                if (!triedEarly && !needsRebuild) {
                    IntBuffer pIndex = stack.mallocInt(1);
                    // The submit thread presents to the same swapchain: never use it at the same time. The last
                    // frame was handed over a whole frame ago, so this rarely waits.
                    long td = Stats.ON ? System.nanoTime() : 0;
                    drainSubmits();
                    if (Stats.ON) Stats.drainNs += System.nanoTime() - td;
                    index = takeFetched();
                    long ta = Stats.ON ? System.nanoTime() : 0;
                    int acquired = index >= 0 ? VK_INCOMPLETE
                        : vkAcquireNextImageKHR(
                            device,
                            swapchain,
                            ACQUIRE_TIMEOUT_NS,
                            imageReady[f],
                            VK_NULL_HANDLE,
                            pIndex);
                    if (Stats.ON) Stats.fAcquireNs += System.nanoTime() - ta;
                    if (acquired == VK_SUCCESS || acquired == VK_SUBOPTIMAL_KHR) index = pIndex.get(0);
                    // No image within the time limit (display off, window hidden): this frame is not shown.
                    else if (index < 0 && acquired != VK_TIMEOUT && acquired != VK_NOT_READY) needsRebuild = true;
                }
                final com.clientm.vulkan.meclipse.Recorder recorder = MeClipse.session;
                final VulkanImage picture = direct ? swapTargets[index] : screen;
                final int recordInto = recorder == null || picture == null ? -1 : recorder.due(System.nanoTime());
                // Converted while the game draws the next frame; the window shows this one once that is done.
                final VkCommandBuffer aside = recordInto >= 0 && direct && asideQueue != null && recorder.hasAside()
                    ? recorder.recordAside(picture.view, picture.width, picture.height, recordInto)
                    : null;
                if (recordInto >= 0 && aside == null) {
                    Barriers.outsideRendering.run();
                    recorder.record(
                        cmd,
                        picture.view,
                        picture.width,
                        picture.height,
                        direct || picture.topDown,
                        recordInto);
                    stamp("recording");
                }
                stamp("present blit");
                if (direct) {
                    // The screen was drawn straight into the window's image: it only has to be handed over.
                    VkCommandBuffer last = aside == null ? cmd : aside;
                    Barriers.full(last);
                    if (recorder != null) recorder.drawDot(
                        last,
                        swapImages[index],
                        VK_IMAGE_LAYOUT_GENERAL,
                        swapFormat == VK_FORMAT_B8G8R8A8_UNORM,
                        swapWidth,
                        swapHeight);
                    Barriers.image(
                        last,
                        swapImages[index],
                        VK_IMAGE_ASPECT_COLOR_BIT,
                        VK_IMAGE_LAYOUT_GENERAL,
                        KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
                    if (aside != null) check(vkEndCommandBuffer(aside), "record a picture");
                } else if (index >= 0 && screen != null) {
                    Barriers.full(cmd);
                    Barriers.image(
                        cmd,
                        swapImages[index],
                        VK_IMAGE_ASPECT_COLOR_BIT,
                        VK_IMAGE_LAYOUT_UNDEFINED,
                        VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                    if (Stats.ON && !copyLogged && frameNumber % 3000 == 0) LOG.info(
                        "present: topDown {} format {} swap format {} size {}x{} swap {}x{}",
                        screen.topDown,
                        screen.format,
                        swapFormat,
                        screen.width,
                        screen.height,
                        swapWidth,
                        swapHeight);
                    if (screen.topDown && screen.format == swapFormat
                        && screen.width == swapWidth
                        && screen.height == swapHeight) {
                        // Same layout, same size, same row order: a plain copy.
                        org.lwjgl.vulkan.VkImageCopy.Buffer copy = org.lwjgl.vulkan.VkImageCopy.calloc(1, stack);
                        copy.get(0)
                            .srcSubresource(
                                s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                    .layerCount(1))
                            .dstSubresource(
                                s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                    .layerCount(1));
                        copy.get(0)
                            .extent()
                            .set(swapWidth, swapHeight, 1);
                        vkCmdCopyImage(
                            cmd,
                            screen.image,
                            VK_IMAGE_LAYOUT_GENERAL,
                            swapImages[index],
                            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                            copy);
                        if (Stats.ON) Stats.fCopies++;
                        if (!copyLogged) {
                            copyLogged = true;
                            LOG.info("Frames are shown by a plain copy ({}x{})", swapWidth, swapHeight);
                        }
                    } else {
                        VkImageBlit.Buffer blit = VkImageBlit.calloc(1, stack);
                        blit.get(0)
                            .srcSubresource(
                                s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                    .layerCount(1))
                            .dstSubresource(
                                s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                    .layerCount(1));
                        // OpenGL keeps row 0 at the bottom; the window wants it at the top (unless already top-down).
                        blit.get(0)
                            .srcOffsets(0)
                            .set(0, screen.topDown ? 0 : screen.height, 0);
                        blit.get(0)
                            .srcOffsets(1)
                            .set(screen.width, screen.topDown ? screen.height : 0, 1);
                        blit.get(0)
                            .dstOffsets(1)
                            .set(swapWidth, swapHeight, 1);
                        vkCmdBlitImage(
                            cmd,
                            screen.image,
                            VK_IMAGE_LAYOUT_GENERAL,
                            swapImages[index],
                            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                            blit,
                            VK_FILTER_NEAREST);
                    }
                    if (recorder != null) {
                        Barriers.full(cmd);
                        recorder.drawDot(
                            cmd,
                            swapImages[index],
                            VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                            swapFormat == VK_FORMAT_B8G8R8A8_UNORM,
                            swapWidth,
                            swapHeight);
                    }
                    Barriers.image(
                        cmd,
                        swapImages[index],
                        VK_IMAGE_ASPECT_COLOR_BIT,
                        VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                        KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
                } else if (index >= 0) {
                    Barriers.image(
                        cmd,
                        swapImages[index],
                        VK_IMAGE_ASPECT_COLOR_BIT,
                        VK_IMAGE_LAYOUT_UNDEFINED,
                        KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
                }
                stamp("end");
                vkEndCommandBuffer(cmd);
                vkResetFences(device, frameDone[f]);
                // Submitting and presenting cost the CPU tens of microseconds each (the driver and Windows do
                // real work there), so they run on their own thread while the game starts on the next frame.
                final VkCommandBuffer done = cmd;
                final int image = index;
                final long fence = frameDone[f];
                final long waitFor = index >= 0 && acquireWaitedFrame != frameNumber ? imageReady[f] : 0;
                final int waitStage = direct ? VK_PIPELINE_STAGE_ALL_COMMANDS_BIT : VK_PIPELINE_STAGE_TRANSFER_BIT;
                final long signal = index >= 0 ? renderDone[index] : 0;
                final long chain = swapchain;
                final long number = frameNumber;
                final long recordTag = recordInto >= 0 ? recorder.tag() : 0;
                long ts = Stats.ON ? System.nanoTime() : 0;
                if (Stats.ON) Stats.handoffStart = ts;
                submitAsync(() -> {
                    try (MemoryStack ps = stackPush()) {
                        VkSubmitInfo submit = VkSubmitInfo.calloc(ps)
                            .sType$Default()
                            .pCommandBuffers(ps.pointers(done));
                        // Only the copy into the window's image has to wait for it to be free; the frame's
                        // drawing into our own images can run before that.
                        if (waitFor != 0) submit.waitSemaphoreCount(1)
                            .pWaitSemaphores(ps.longs(waitFor))
                            .pWaitDstStageMask(ps.ints(waitStage));
                        if (aside != null) submit.pSignalSemaphores(ps.longs(recorder.handover(recordInto)));
                        else if (recordInto >= 0) {
                            // The encoder waits for this frame's number on MeClipse's own semaphore.
                            long timeline = recorder.timeline();
                            submit.pSignalSemaphores(signal != 0 ? ps.longs(timeline, signal) : ps.longs(timeline))
                                .pNext(
                                    org.lwjgl.vulkan.VkTimelineSemaphoreSubmitInfo.calloc(ps)
                                        .sType$Default()
                                        .signalSemaphoreValueCount(signal != 0 ? 2 : 1)
                                        .pSignalSemaphoreValues(signal != 0 ? ps.longs(number, 0) : ps.longs(number))
                                        .address());
                        } else if (signal != 0) submit.pSignalSemaphores(ps.longs(signal));
                        check(vkQueueSubmit(queue, submit, fence), "submit a frame");
                        if (aside != null) check(
                            vkQueueSubmit(
                                asideQueue,
                                VkSubmitInfo.calloc(ps)
                                    .sType$Default()
                                    .pCommandBuffers(ps.pointers(aside))
                                    .waitSemaphoreCount(1)
                                    .pWaitSemaphores(ps.longs(recorder.handover(recordInto)))
                                    .pWaitDstStageMask(ps.ints(VK_PIPELINE_STAGE_ALL_COMMANDS_BIT))
                                    .pSignalSemaphores(ps.longs(recorder.timeline(), signal))
                                    .pNext(
                                        org.lwjgl.vulkan.VkTimelineSemaphoreSubmitInfo.calloc(ps)
                                            .sType$Default()
                                            .signalSemaphoreValueCount(2)
                                            .pSignalSemaphoreValues(ps.longs(number, 0))
                                            .address()),
                                VK_NULL_HANDLE),
                            "submit a picture");
                        if (recordInto >= 0) recorder.submitted(recordInto, recordTag, number);
                        submittedFrame = number;
                        if (Stats.ON) Stats.submitNs += System.nanoTime() - Stats.handoffStart;
                        if (image >= 0) {
                            int presented = vkQueuePresentKHR(
                                queue,
                                VkPresentInfoKHR.calloc(ps)
                                    .sType$Default()
                                    .pWaitSemaphores(ps.longs(signal))
                                    .swapchainCount(1)
                                    .pSwapchains(ps.longs(chain))
                                    .pImageIndices(ps.ints(image)));
                            if (presented == VK_ERROR_OUT_OF_DATE_KHR || presented == VK_SUBOPTIMAL_KHR)
                                needsRebuild = true;
                            else if (presented != VK_SUCCESS) check(presented, "present a frame");
                            fetchAhead(chain);
                        }
                    }
                    if (Stats.ON) Stats.presentDoneNs += System.nanoTime() - Stats.handoffStart;
                });
                if (Stats.ON) Stats.handoffNs += System.nanoTime() - ts;
            }
        } finally {
            // Even if submitting failed, this command buffer is finished; the next frame starts a fresh one.
            recording = false;
            frameNumber++;
        }
    }

    // ------------------------------------------------------------------ pipeline cache

    /** Compiled pipelines kept between launches, so a state seen before costs no compile stutter. */
    private static final java.io.File CACHE_FILE = new java.io.File("clientm-vk-pipelines.bin");
    private long pipelineCache;

    long pipelineCache() {
        return pipelineCache;
    }

    private void createPipelineCache() {
        byte[] saved = null;
        try {
            if (CACHE_FILE.isFile()) saved = java.nio.file.Files.readAllBytes(CACHE_FILE.toPath());
        } catch (java.io.IOException e) {
            LOG.warn("Could not read the pipeline cache: {}", e.toString());
        }
        java.nio.ByteBuffer data = saved == null ? null
            : MemoryUtil.memAlloc(saved.length)
                .put(saved);
        if (data != null) data.flip();
        try (MemoryStack stack = stackPush()) {
            org.lwjgl.vulkan.VkPipelineCacheCreateInfo info = org.lwjgl.vulkan.VkPipelineCacheCreateInfo.calloc(stack)
                .sType$Default()
                .pInitialData(data);
            LongBuffer handle = stack.mallocLong(1);
            // The driver ignores data from another driver or card, so a stale file is harmless.
            int result = vkCreatePipelineCache(device, info, null, handle);
            if (result != VK_SUCCESS && data != null) {
                info.pInitialData(null);
                result = vkCreatePipelineCache(device, info, null, handle);
            }
            pipelineCache = result == VK_SUCCESS ? handle.get(0) : VK_NULL_HANDLE;
        } finally {
            if (data != null) MemoryUtil.memFree(data);
        }
        if (saved != null) LOG.info("Pipeline cache loaded ({} KB)", saved.length / 1024);
    }

    private void savePipelineCache() {
        if (pipelineCache == VK_NULL_HANDLE) return;
        try (MemoryStack stack = stackPush()) {
            org.lwjgl.PointerBuffer size = stack.mallocPointer(1);
            if (vkGetPipelineCacheData(device, pipelineCache, size, null) != VK_SUCCESS || size.get(0) == 0) return;
            java.nio.ByteBuffer data = MemoryUtil.memAlloc((int) size.get(0));
            try {
                if (vkGetPipelineCacheData(device, pipelineCache, size, data) == VK_SUCCESS) {
                    byte[] bytes = new byte[(int) size.get(0)];
                    data.get(bytes);
                    java.nio.file.Files.write(CACHE_FILE.toPath(), bytes);
                }
            } finally {
                MemoryUtil.memFree(data);
            }
        } catch (java.io.IOException e) {
            LOG.warn("Could not save the pipeline cache: {}", e.toString());
        }
        vkDestroyPipelineCache(device, pipelineCache, null);
        pipelineCache = VK_NULL_HANDLE;
    }

    void destroy() {
        if (device != null) {
            drainSubmits();
            submitter.shutdown();
            MeClipse.shutdown(org.lwjgl.sdl.SDLEvents::SDL_PumpEvents);
            waitIdle();
            savePipelineCache();
            try {
                beforeDestroy.run();
            } catch (Throwable t) {
                LOG.warn("Freeing the renderer's objects failed: {}", t.toString());
            }
            if (timer != null) timer.destroy();
            for (List<Runnable> work : deferred) {
                for (Runnable r : work) r.run();
                work.clear();
            }
            // Released small buffers went back to the pool above; free those last.
            VulkanBuffer.drainPool(this);
            for (long s : renderDone) vkDestroySemaphore(device, s, null);
            for (long v : swapViews) vkDestroyImageView(device, v, null);
            swapViews = new long[0];
            for (Fetched f : fetched) vkDestroySemaphore(device, f.ready, null);
            for (long signal : freeSignals) vkDestroySemaphore(device, signal, null);
            for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
                if (imageReady[i] != 0) vkDestroySemaphore(device, imageReady[i], null);
                if (frameDone[i] != 0) vkDestroyFence(device, frameDone[i], null);
            }
            if (commandPool != 0) vkDestroyCommandPool(device, commandPool, null);
            if (swapchain != 0) vkDestroySwapchainKHR(device, swapchain, null);
            vkDestroyDevice(device, null);
            device = null;
        }
        if (instance != null) {
            if (surface != 0) vkDestroySurfaceKHR(instance, surface, null);
            Validation.detach(instance);
            vkDestroyInstance(instance, null);
            instance = null;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String presentModeName(int mode) {
        switch (mode) {
            case VK_PRESENT_MODE_IMMEDIATE_KHR:
                return "immediate";
            case VK_PRESENT_MODE_MAILBOX_KHR:
                return "mailbox";
            case VK_PRESENT_MODE_FIFO_KHR:
                return "fifo";
            default:
                return String.valueOf(mode);
        }
    }

    static void check(int result, String what) {
        if (result != VK_SUCCESS)
            throw new IllegalStateException("Vulkan could not " + what + " (error " + result + ")");
    }
}
