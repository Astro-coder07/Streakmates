package com.streakmates.app;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class StreakmatesFcmService extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(RemoteMessage message) {
        if (MainActivity.visible) return; // the app shows its own in-app toast
        Map<String, String> data = message.getData();
        String title = data.get("title");
        String body = data.get("body");
        if (title == null && message.getNotification() != null) {
            title = message.getNotification().getTitle();
            body = message.getNotification().getBody();
        }
        Notifier.show(this, title == null ? "Streakmates" : title,
                body == null ? "" : body, data.get("tag"));
    }

    @Override
    public void onNewToken(String token) {
        // The web app reads the current token the next time it opens.
    }
}
