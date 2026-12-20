package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Checks that the live screen is usable with large text, on a small phone and on a tablet. */
@RunWith(AndroidJUnit4.class)
public class LiveLayoutTest {
    private static final int MIN_TOUCH_DP = 48;

    @Test
    public void everythingFitsWithNormalAndLargeText() throws Exception {
        int[][] screens = {{360, 640}, {800, 1280}};
        for (int[] screen : screens) {
            for (float fontScale : new float[] {1, 2}) {
                check(screen[0], screen[1], fontScale);
            }
        }
    }

    private static void check(int widthDp, int heightDp, float fontScale) throws Exception {
        String name = widthDp + "dp, text x" + fontScale;
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration configuration = new Configuration(app.getResources().getConfiguration());
        configuration.fontScale = fontScale;
        Context context = new ContextThemeWrapper(
                app.createConfigurationContext(configuration), R.style.AppTheme);
        float density = context.getResources().getDisplayMetrics().density;
        View[] holder = new View[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            View root = LayoutInflater.from(context).inflate(R.layout.activity_live, null);
            // The longest texts of the app.
            root.<TextView>findViewById(R.id.status).setText(R.string.live_reconnecting);
            root.<TextView>findViewById(R.id.sound).setText(R.string.sound_missing);
            int width = Math.round(widthDp * density);
            int height = Math.round(heightDp * density);
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, height);
            holder[0] = root;
        });
        View root = holder[0];
        save(root, app, widthDp + "_" + fontScale + ".png");

        assertFalse("A focusable parent joins all texts for a screen reader", root.isFocusable());
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS,
                root.findViewById(R.id.preview).getImportantForAccessibility());
        List<TextView> texts = new ArrayList<>();
        addTexts(root.findViewById(R.id.controls), texts);
        assertEquals(9, texts.size());
        for (TextView text : texts) {
            String message = name + ": " + text.getText();
            assertTrue(message, text.getText().length() > 0 || text.getHint().length() > 0);
            assertTrue(message, text.getLayout().getHeight() + text.getPaddingTop()
                    + text.getPaddingBottom() <= text.getHeight());
            for (int line = 0; line < text.getLayout().getLineCount(); line++) {
                assertEquals(message, 0, text.getLayout().getEllipsisCount(line));
            }
            if (text.isClickable()) {
                assertTrue(message, text.getHeight() >= MIN_TOUCH_DP * density);
                assertTrue(message, text.getWidth() >= MIN_TOUCH_DP * density);
            }
        }
        // The main button must be on the screen without scrolling, also on a small phone.
        if (fontScale == 1) {
            View connect = root.findViewById(R.id.connect);
            assertTrue(name, connect.getBottom() <= root.findViewById(R.id.controls).getHeight());
        }
    }

    private static void addTexts(View view, List<TextView> texts) {
        if (view instanceof TextView) {
            texts.add((TextView) view);
        } else if (view instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) {
                addTexts(((ViewGroup) view).getChildAt(i), texts);
            }
        }
    }

    private static void save(View view, Context app, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.BLACK);
        view.draw(canvas);
        try (FileOutputStream out = new FileOutputStream(new File(app.getCacheDir(), name))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }
}
