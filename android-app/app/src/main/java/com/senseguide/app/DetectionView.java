package com.senseguide.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Shows an image with its detection boxes. */
public final class DetectionView extends View {
    private final Paint imagePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textBackground = new Paint();
    private final RectF rect = new RectF();
    private Bitmap image;
    private List<DetectedObject> detections = Collections.emptyList();

    public DetectionView(Context context, AttributeSet attributes) {
        super(context, attributes);
        float density = getResources().getDisplayMetrics().density;
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(3 * density);
        boxPaint.setColor(Color.YELLOW);
        textPaint.setTextSize(14 * density);
        textPaint.setColor(Color.BLACK);
        textBackground.setColor(Color.YELLOW);
    }

    public void show(Bitmap image, List<DetectedObject> detections) {
        this.image = image;
        this.detections = detections;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (image == null) {
            return;
        }
        float scale = Math.min((float) getWidth() / image.getWidth(),
                (float) getHeight() / image.getHeight());
        float offsetX = (getWidth() - image.getWidth() * scale) / 2;
        float offsetY = (getHeight() - image.getHeight() * scale) / 2;
        rect.set(offsetX, offsetY, offsetX + image.getWidth() * scale,
                offsetY + image.getHeight() * scale);
        canvas.drawBitmap(image, null, rect, imagePaint);

        for (DetectedObject detection : detections) {
            rect.set(offsetX + detection.left * scale, offsetY + detection.top * scale,
                    offsetX + detection.right * scale, offsetY + detection.bottom * scale);
            canvas.drawRect(rect, boxPaint);
            String text = String.format(Locale.US, "%s %.2f",
                    DecisionEngine.nameOf(detection.label), detection.confidence);
            float bottom = rect.top + textPaint.getTextSize() * 1.2f;
            canvas.drawRect(rect.left, rect.top, rect.left + textPaint.measureText(text), bottom,
                    textBackground);
            canvas.drawText(text, rect.left, rect.top + textPaint.getTextSize(), textPaint);
        }
    }
}
