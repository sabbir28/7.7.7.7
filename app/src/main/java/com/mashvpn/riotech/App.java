package com.mashvpn.riotech;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.util.Log;

import com.bumptech.glide.Glide;
import com.bumptech.glide.MemoryCategory;

public class App extends Application {

    private static final String TAG = "AppMemory";

    @Override
    public void onCreate() {
        super.onCreate();

        // Optimize Glide image loading memory category to LOW to minimize RAM consumption
        try {
            Glide.get(this).setMemoryCategory(MemoryCategory.LOW);
        } catch (Exception e) {
            Log.e(TAG, "Failed to set Glide MemoryCategory: " + e.getMessage());
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        try {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                Glide.get(this).clearMemory();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error clearing Glide memory: " + e.getMessage());
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        try {
            Glide.get(this).clearMemory();
        } catch (Exception e) {
            Log.e(TAG, "Error clearing Glide memory on low memory: " + e.getMessage());
        }
    }
}
