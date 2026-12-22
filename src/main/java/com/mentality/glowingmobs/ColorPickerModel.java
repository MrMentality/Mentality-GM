package com.mentality.glowingmobs;

import java.awt.Color;

/** Exact RGB draft plus HSV controls. No side effects on the installed rule. */
final class ColorPickerModel {
    private static final float END = Math.nextDown(1.0F);
    private final float[] hsv = new float[3];
    private int rgb;
    private Integer original;
    private Integer draft;

    void reset(Integer original) {
        this.original = original;
        setRgb(original != null && original >= 0 ? original : 0xFFFFFF);
        draft = original;
    }
    void setRgb(int value) {
        if (value < 0 || value > 0xFFFFFF) throw new IllegalArgumentException("color");
        rgb = value;
        Color.RGBtoHSB(value >>> 16, (value >>> 8) & 255, value & 255, hsv);
        draft = value;
    }
    void hide() { draft = -1; }
    void inherit() { draft = null; }
    int rgb() { return rgb; }
    float hue() { return hsv[0]; }
    float saturation() { return hsv[1]; }
    float value() { return hsv[2]; }
    Integer draft() { return draft; }
    boolean dirty() { return !java.util.Objects.equals(original,draft); }

    void selectHue(double y, int height) {
        hsv[0] = Math.min(END, fraction(y, height));
        fromHsv();
    }
    void selectSV(double x, double y, int width, int height) {
        hsv[1] = fraction(x,width);
        hsv[2] = 1.0F - fraction(y,height);
        fromHsv();
    }
    private void fromHsv() {
        rgb = rgb(hue(),saturation(),value());
        draft = rgb;
    }
    static int rgb(float h, float s, float v) { return Color.HSBtoRGB(h,s,v) & 0xFFFFFF; }
    static float fraction(double coord,int count) {
        if (count < 2 || Double.isNaN(coord)) return 0.0F;
        return (float)Math.max(0.0,Math.min(1.0,coord/(count-1)));
    }
}
