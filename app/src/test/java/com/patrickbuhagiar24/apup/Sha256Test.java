package com.patrickbuhagiar24.apup;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.Charset;

import static org.junit.Assert.assertEquals;

public class Sha256Test {

    // Well-known SHA-256 test vectors.
    private static final String SHA256_OF_ABC =
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static final String SHA256_OF_EMPTY =
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

    @Test
    public void hashBytesMatchesKnownVector() {
        assertEquals(SHA256_OF_ABC,
                Sha256.hashBytes("abc".getBytes(Charset.forName("UTF-8"))));
    }

    @Test
    public void hashBytesOfEmptyInput() {
        assertEquals(SHA256_OF_EMPTY, Sha256.hashBytes(new byte[0]));
    }

    @Test
    public void hashFileMatchesHashBytes() throws Exception {
        File file = File.createTempFile("sha256-test", ".bin");
        try {
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write("abc".getBytes(Charset.forName("UTF-8")));
            } finally {
                out.close();
            }
            assertEquals(SHA256_OF_ABC, Sha256.hashFile(file));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
