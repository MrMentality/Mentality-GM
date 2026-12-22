package com.mentality.glowingmobs;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ColorPickerModelTest {
    @Test void hexAndPalettePreserveExactRgbUntilSliderChanges() {
        ColorPickerModel picker = new ColorPickerModel();
        picker.reset(0x107BC4);
        assertEquals(0x107BC4,picker.rgb());
        assertFalse(picker.dirty());
        picker.setRgb(0x0102FE);
        assertEquals(0x0102FE,picker.rgb());
        assertEquals(0x0102FE,picker.draft());
        assertTrue(picker.dirty());
        picker.reset(0x0102FE);
        assertFalse(picker.dirty());
    }
    @Test void saturationAndValueLandOnExpectedCorners() {
        ColorPickerModel picker=new ColorPickerModel();
        picker.reset(0xFF0000);
        picker.selectSV(0,0,81,39);
        assertEquals(0xFFFFFF,picker.rgb());
        picker.selectSV(80,0,81,39);
        assertEquals(0xFF0000,picker.rgb());
        picker.selectSV(80,38,81,39);
        assertEquals(0x000000,picker.rgb());
    }
    @Test void hueSliderMatchesRainbowAndClampsDrag() {
        ColorPickerModel picker=new ColorPickerModel();
        picker.reset(0xFF0000);
        picker.selectHue(20,61); assertEquals(0x00FF00,picker.rgb());
        picker.selectHue(40,61); assertEquals(0x0000FF,picker.rgb());
        picker.selectHue(-500,61); assertEquals(0xFF0000,picker.rgb());
        picker.selectHue(1e6,61); assertEquals(0xFF0000,picker.rgb());
        picker.selectSV(-10,-10,81,39);assertEquals(0xFFFFFF,picker.rgb());
        picker.selectSV(1000,1000,81,39);assertEquals(0x000000,picker.rgb());
    }
    @Test void blackHiddenAndInheritedAreDistinctDraftStates() {
        ColorPickerModel picker=new ColorPickerModel();
        picker.reset(null);
        assertFalse(picker.dirty());
        assertNull(picker.draft());
        picker.hide();assertEquals(-1,picker.draft());assertTrue(picker.dirty());
        picker.setRgb(0);assertEquals(0,picker.draft());assertTrue(picker.dirty());
        picker.inherit();assertNull(picker.draft());assertFalse(picker.dirty());
    }
    @Test void smallOrInvalidCoordinatesRemainBounded() {
        assertEquals(0,ColorPickerModel.fraction(Double.NaN,20));
        assertEquals(0,ColorPickerModel.fraction(5,1));
        assertEquals(1,ColorPickerModel.fraction(Double.POSITIVE_INFINITY,72));
        assertEquals(0,ColorPickerModel.fraction(Double.NEGATIVE_INFINITY,72));
    }
}
