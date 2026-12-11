package com.hp.machineryjs.blueprint;

/**
 * 可变层数多方块的可重复图层规格：指定某一层相对控制器的 Y 偏移以及允许的最小/最大叠层数。
 */
public record RepeatableLayerSpec(
        int layerRelY,
        int minRepeat,
        int maxRepeat
) {
    public static final int MAX_ALLOWED_REPEAT = 32;

    public RepeatableLayerSpec {
        if (layerRelY == 0) {
            throw new IllegalArgumentException("可重复图层不能是控制器所在层");
        }
        if (minRepeat < 1) {
            throw new IllegalArgumentException("可重复图层最小叠层数必须 >= 1，当前：" + minRepeat);
        }
        if (maxRepeat < minRepeat) {
            throw new IllegalArgumentException("可重复图层最大叠层数 (" + maxRepeat + ") 不能小于最小叠层数 (" + minRepeat + ")");
        }
        if (maxRepeat > MAX_ALLOWED_REPEAT) {
            throw new IllegalArgumentException("可重复图层最大叠层数不能超过 " + MAX_ALLOWED_REPEAT + "，当前：" + maxRepeat);
        }
    }
}
