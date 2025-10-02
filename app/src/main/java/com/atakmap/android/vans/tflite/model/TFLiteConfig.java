package com.atakmap.android.vans.tflite.model;

import androidx.annotation.NonNull;

import gov.tak.api.annotation.DontObfuscate;

@DontObfuscate
public class TFLiteConfig {
    public enum Algorithm {
        SSD,
        YOLO(4, 8);

        public int
                min = Integer.MIN_VALUE,
                max = Integer.MAX_VALUE;

        public boolean handleVersions = false;

        Algorithm() {}

        Algorithm(int min, int max) {
            this.min = min;
            this.max = max;
            handleVersions = true;
        }
    }

    public String algorithm = null;

    public boolean
            isTiny = false,
            isQuantized = false;

    public Algorithm getAlgorithm() {
        try {
            String[] parts = algorithm.split("v");
            return Algorithm.valueOf(parts[0].trim());
        }catch (Exception e) {
            return Algorithm.SSD;
        }
    }

    public int getVersion() {
        try {

            int version = 0;
            String[] parts = algorithm.split("v");
            if (parts.length > 1)
                version = Integer.parseInt(parts[1]);
            return version;
        }catch (Exception e) {
            return 0;
        }
    }

    @NonNull
    @Override
    public String toString() {
        return "TFLiteConfig [algorithm=" + algorithm + ", isTiny=" + isTiny + ", isQuantized=" + isQuantized;
    }
}