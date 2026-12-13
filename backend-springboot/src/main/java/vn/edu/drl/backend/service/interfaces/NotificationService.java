package vn.edu.drl.backend.service.interfaces;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.drl.backend.dao.NotificationRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.model.Notification;
import vn.edu.drl.backend.model.User;

import java.util.List;
import java.util.HashMap;
import java.util.Map;


public interface NotificationService {
    void createNotification(Long userId, String title, String content, NotificationType type, String linkUrl);
    void createBatchNotifications(List<User> recipients, String title, String content, NotificationType type, String linkUrl);
    void createBatchNotificationsAsync(List<User> recipients, String title, String content, NotificationType type, String linkUrl);
    Map<String, Object> getNotifications(Long userId, Pageable pageable);
    default Map<String, Object> getNotifications(Long userId, Pageable pageable, boolean unreadOnly) {
        return getNotifications(userId, pageable);
    }
    void markAsRead(Long id, Long userId);
    void markAllAsRead(Long userId);
}
