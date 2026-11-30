package com.talkcs.backend.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImageTypesTests {

    @Test
    void detectsRasterImagesByTheirFirstBytes() {
        assertThat(ImageTypes.detect(new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})).isEqualTo("image/png");
        assertThat(ImageTypes.detect(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).isEqualTo("image/jpeg");
        assertThat(ImageTypes.detect("GIF89a".getBytes())).isEqualTo("image/gif");
        assertThat(ImageTypes.detect("RIFF\0\0\0\0WEBPVP8 ".getBytes())).isEqualTo("image/webp");
    }

    @Test
    void rejectsEverythingElse() {
        assertThat(ImageTypes.detect("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes())).isNull();
        assertThat(ImageTypes.detect("<html><script>".getBytes())).isNull();
        assertThat(ImageTypes.detect(new byte[]{1, 2})).isNull();
        assertThat(ImageTypes.detect(null)).isNull();
    }
}
