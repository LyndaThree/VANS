package com.atakmap.android.vans.util;

import android.graphics.Bitmap;

public interface BitmapProvider {

    /**
     * Start up the provider.
     *
     * @return Whether or not the provider started successfully
     */
    boolean startup();

    /**
     * Get a bitmap.
     *
     * @return A bitmap
     */
    Bitmap getBitmap();

    /**
     * Shut down the provider.
     */
    void shutdown();
}
