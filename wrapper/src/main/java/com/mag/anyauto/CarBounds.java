package com.mag.anyauto;

/** Tracks callback order on the Mirror worker. A visible report can't overrule a later stable one. */
final class CarBounds {
    private boolean visibleNewer;

    void stableReported() { visibleNewer = false; }
    void visibleReported() { visibleNewer = true; }

    boolean restoreFull(int width, int height, int stableWidth, int visibleWidth, int visibleHeight) {
        return width > 0 && height > 0 && visibleNewer
                && (stableWidth == 0 || stableWidth < width * 0.8f)
                && visibleWidth >= width * 0.8f && visibleHeight >= height * 0.8f;
    }
}
