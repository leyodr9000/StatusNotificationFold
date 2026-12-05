package dev.pixelos.statusfold;

public final class ChannelKeyTest {
    public static void main(String[] args) {
        expect("com.coolapk.market/3", ChannelKey.forNotification(0, "com.coolapk.market", "3"));
        expect("android/USB", ChannelKey.forNotification(-1, "android", "USB"));
        expect("10:com.coolapk.market/3", ChannelKey.forNotification(10, "com.coolapk.market", "3"));
        System.out.println("Channel key tests passed");
    }

    private static void expect(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }
}
