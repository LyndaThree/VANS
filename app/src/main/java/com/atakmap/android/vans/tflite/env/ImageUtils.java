package com.atakmap.android.vans.tflite.env;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Environment;

import com.atakmap.coremap.log.Log;
import com.imagepreprocess.android.imagepreprocess.ImagePreProcessor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** Utility class for manipulating images. */
public class ImageUtils {
    // This value is 2 ^ 18 - 1, and is used to clamp the RGB values before their ranges
    // are normalized to eight bits.
    static final int kMaxChannelValue = 262143;
    static final boolean USE_NATIVE_PREPROCESSOR = true;

    /**
     * Utility method to compute the allocated size in bytes of a YUV420SP image of the given
     * dimensions.
     */
    public static int getYUVByteSize(final int width, final int height) {
        // The luminance plane requires 1 byte per pixel.
        final int ySize = width * height;

        // The UV plane works on 2x2 blocks, so dimensions with odd size must be rounded up.
        // Each 2x2 block takes 2 bytes to encode, one each for U and V.
        final int uvSize = ((width + 1) / 2) * ((height + 1) / 2) * 2;

        return ySize + uvSize;
    }

    /**
     * Saves a Bitmap object to disk for analysis.
     *
     * @param bitmap The bitmap to save.
     */
    public static void saveBitmap(final Bitmap bitmap) {
        saveBitmap(bitmap, "preview.png");
    }

    /**
     * Saves a Bitmap object to disk for analysis.
     *
     * @param bitmap The bitmap to save.
     * @param filename The location to save the bitmap to.
     */
    public static void saveBitmap(final Bitmap bitmap, final String filename) {
        final String root = Environment.getExternalStorageDirectory()
                .getAbsolutePath() + File.separator + "tensorflow";
        Log.i("ImageUtils", String.format("Saving %dx%d bitmap to %s.",
                bitmap.getWidth(), bitmap.getHeight(), root));
        final File myDir = new File(root);
        FileOutputStream out = null;

        if (!myDir.mkdirs()) {
            Log.i("ImageUtils", "Make dir failed");
        }

        final String fname = filename;
        final File file = new File(myDir, fname);
        if (file.exists()) {
            file.delete();
        }
        try {
            out = new FileOutputStream(file);
            bitmap.compress(Bitmap.CompressFormat.PNG, 99, out);
            out.flush();
        } catch (final Exception e) {
            Log.e("ImageUtils", "Exception!");
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException e) {
                    Log.e("ImageUtils", "Couldn't close File: " + file, e);
                }
            }
        }
    }

    public static void convertYUV420SPToARGB8888(byte[] input, int width,
            int height, int[] output) {
        final int frameSize = width * height;
        for (int j = 0, yp = 0; j < height; j++) {
            int uvp = frameSize + (j >> 1) * width;
            int u = 0;
            int v = 0;

            for (int i = 0; i < width; i++, yp++) {
                int y = 0xff & input[yp];
                if ((i & 1) == 0) {
                    v = 0xff & input[uvp++];
                    u = 0xff & input[uvp++];
                }

                output[yp] = YUV2RGB(y, u, v);
            }
        }
    }

    private static int YUV2RGB(int y, int u, int v) {
        // Adjust and check YUV values
        y = Math.max((y - 16), 0);
        u -= 128;
        v -= 128;

        // This is the floating point equivalent. We do the conversion in integer
        // because some Android devices do not have floating point in hardware.
        // nR = (int)(1.164 * nY + 2.018 * nU);
        // nG = (int)(1.164 * nY - 0.813 * nV - 0.391 * nU);
        // nB = (int)(1.164 * nY + 1.596 * nV);
        int y1192 = 1192 * y;
        int r = (y1192 + 1634 * v);
        int g = (y1192 - 833 * v - 400 * u);
        int b = (y1192 + 2066 * u);

        // Clipping RGB values to be inside boundaries [ 0 , kMaxChannelValue ]
        r = r > kMaxChannelValue ? kMaxChannelValue : (Math.max(r, 0));
        g = g > kMaxChannelValue ? kMaxChannelValue : (Math.max(g, 0));
        b = b > kMaxChannelValue ? kMaxChannelValue : (Math.max(b, 0));

        return 0xff000000 | ((r << 6) & 0xff0000) | ((g >> 2) & 0xff00)
                | ((b >> 10) & 0xff);
    }

    public static void convertYUV420ToARGB8888(
            byte[] yData,
            byte[] uData,
            byte[] vData,
            int width,
            int height,
            int yRowStride,
            int uvRowStride,
            int uvPixelStride,
            int[] out) {
        int yp = 0;
        for (int j = 0; j < height; j++) {
            int pY = yRowStride * j;
            int pUV = uvRowStride * (j >> 1);

            for (int i = 0; i < width; i++) {
                int uv_offset = pUV + (i >> 1) * uvPixelStride;

                out[yp++] = YUV2RGB(0xff & yData[pY + i],
                        0xff & uData[uv_offset], 0xff & vData[uv_offset]);
            }
        }
    }

    /**
     * Returns a transformation matrix from one reference frame into another. Handles cropping (if
     * maintaining aspect ratio is desired) and rotation.
     *
     * @param srcWidth Width of source frame.
     * @param srcHeight Height of source frame.
     * @param dstWidth Width of destination frame.
     * @param dstHeight Height of destination frame.
     * @param applyRotation Amount of rotation to apply from one frame to another. Must be a multiple
     *     of 90.
     * @param maintainAspectRatio If true, will ensure that scaling in x and y remains constant,
     *     cropping the image if necessary.
     * @return The transformation fulfilling the desired requirements.
     */
    public static Matrix getTransformationMatrix(
            final int srcWidth,
            final int srcHeight,
            final int dstWidth,
            final int dstHeight,
            final int applyRotation,
            final boolean maintainAspectRatio) {
        final Matrix matrix = new Matrix();

        if (applyRotation != 0) {
            if (applyRotation % 90 != 0) {
                Log.w("ImageUtils", String.format("Rotation of %d % 90 != 0",
                        applyRotation));
            }

            // Translate so center of image is at origin.
            matrix.postTranslate(-srcWidth / 2.0f, -srcHeight / 2.0f);

            // Rotate around origin.
            matrix.postRotate(applyRotation);
        }

        // Account for the already applied rotation, if any, and then determine how
        // much scaling is needed for each axis.
        final boolean transpose = (Math.abs(applyRotation) + 90) % 180 == 0;

        final int inWidth = transpose ? srcHeight : srcWidth;
        final int inHeight = transpose ? srcWidth : srcHeight;

        // Apply scaling if necessary.
        if (inWidth != dstWidth || inHeight != dstHeight) {
            final float scaleFactorX = dstWidth / (float) inWidth;
            final float scaleFactorY = dstHeight / (float) inHeight;

            if (maintainAspectRatio) {
                // Scale by minimum factor so that dst is filled completely while
                // maintaining the aspect ratio. Some image may fall off the edge.
                final float scaleFactor = Math.max(scaleFactorX, scaleFactorY);
                matrix.postScale(scaleFactor, scaleFactor);
            } else {
                // Scale exactly to fill dst from src.
                matrix.postScale(scaleFactorX, scaleFactorY);
            }
        }

        if (applyRotation != 0) {
            // Translate back from origin centered reference to destination frame.
            matrix.postTranslate(dstWidth / 2.0f, dstHeight / 2.0f);
        }

        return matrix;
    }

    /**
     * Returns a bitmap which is the given bitmap cropped to the given aspect ratio.
     * @param bitmap The given bitmap.
     * @param ar The given aspect ratio (width / height).
     * @return The cropped bitmap.
     */
    public static Bitmap cropToAspectRatio(Bitmap bitmap, float ar) {
        float
                b_w = bitmap.getWidth(),
                b_h = bitmap.getHeight(),
                b_ar = b_w/b_h;

        if (b_ar == ar)
            return bitmap;

        int
                w = (int) (b_ar < ar ? b_w : b_h * ar),
                h = (int) (b_ar > ar ? b_h : b_w / ar),
                x = (int) ((b_w - w) / 2),
                y = (int) ((b_h - h) / 2);

        return Bitmap.createBitmap(bitmap, x, y, w, h);
    }

    public static ByteBuffer preProcessImageData(Bitmap bitmap, int width, int height){
        Bitmap resizedBitmap = resizeIfNeeded(bitmap,width,height);
        byte[] byteArray = convertBitmapToByteArrayUncompressed(resizedBitmap);

        if(USE_NATIVE_PREPROCESSOR) {
            //Performance is about 6-10ms on s20TE
            byte[] output = ImagePreProcessor.preProcessImageDataJni(byteArray);
            return ByteBuffer.wrap(output);
        }

        int inputSize = byteArray.length;
        int outputSize = inputSize * 3;
        ByteBuffer outputArray = ByteBuffer.allocateDirect(outputSize);

        //Performance is about 40-60ms on s20TE
        for(int i = 0; i < inputSize; i++){
            if((i + 1) % 4 != 0){
                outputArray.putFloat(byteArray[i]/255.0f);
            }
        }
        outputArray.rewind();
        return outputArray;
    }

    private static Bitmap resizeIfNeeded(Bitmap bitmap, int width, int height){
        if(bitmap.getWidth() != width || bitmap.getHeight()!=height)
            return Bitmap.createScaledBitmap(bitmap,width,height,false);
        else
            return bitmap;
    }

    private static byte[] convertBitmapToByteArrayUncompressed(Bitmap bitmap){
        ByteBuffer byteBuffer = ByteBuffer.allocate(bitmap.getByteCount());
        bitmap.copyPixelsToBuffer(byteBuffer);
        byteBuffer.rewind();
        return byteBuffer.array();
    }
}
