package com.senseguide.app;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class MjpegReaderTest {
    private static final String BOUNDARY = "\r\n--123456789000000000000987654321\r\n";

    private static byte[] part(String headers, byte[] data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((BOUNDARY + headers + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        out.write(data);
        return out.toByteArray();
    }

    private static byte[] part(byte[] data) throws IOException {
        return part("Content-Type: image/jpeg\r\nContent-Length: " + data.length
                + "\r\nX-Timestamp: 12.345000", data);
    }

    private static MjpegReader reader(byte[]... parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.write(part);
        }
        // One byte at a time, like a slow network.
        InputStream slow = new ByteArrayInputStream(out.toByteArray()) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(len, 1));
            }
        };
        return new MjpegReader(slow);
    }

    @Test
    public void framesAreReadInOrder() throws IOException {
        byte[] first = {1, '\r', '\n', '\r', '\n', '-', '-', 2};
        byte[] second = {3, 4};
        MjpegReader reader = reader(part(first), part(second));
        assertArrayEquals(first, reader.next().jpeg);
        assertArrayEquals(second, reader.next().jpeg);
    }

    @Test
    public void headerNamesIgnoreCase() throws IOException {
        assertArrayEquals(new byte[] {5},
                reader(part("content-length: 1", new byte[] {5})).next().jpeg);
    }

    @Test
    public void cutFrameIsNotReturned() throws IOException {
        byte[] whole = part(new byte[] {1, 2, 3, 4});
        byte[] cut = java.util.Arrays.copyOf(whole, whole.length - 2);
        assertThrows(EOFException.class, () -> reader(cut).next());
    }

    @Test
    public void wrongDataIsRejected() {
        assertThrows(IOException.class,
                () -> reader(part("Content-Length: 999999999", new byte[1])).next());
        assertThrows(IOException.class,
                () -> reader(part("Content-Length: abc", new byte[1])).next());
        assertThrows(IOException.class, () -> reader(new byte[5000]).next());
    }
}
