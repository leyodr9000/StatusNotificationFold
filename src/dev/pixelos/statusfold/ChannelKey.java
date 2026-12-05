package dev.pixelos.statusfold;

final class ChannelKey {
    private ChannelKey() {}

    static String forNotification(int userId, String packageName, String channel) {
        String key = packageName + '/' + channel;
        // The original module stored owner and system-wide choices without a user prefix.
        return userId <= 0 ? key : userId + ":" + key;
    }
}
