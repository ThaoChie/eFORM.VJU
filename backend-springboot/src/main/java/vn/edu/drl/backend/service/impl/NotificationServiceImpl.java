package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.NotificationService;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.drl.backend.dao.NotificationRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.model.Notification;
import vn.edu.drl.backend.model.User;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    @Transactional
    public void createNotification(Long userId, String title, String content, NotificationType type, String linkUrl) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setContent(content);
        notification.setType(type);
        notification.setLinkUrl(linkUrl);
        
        Notification saved = notificationRepository.save(notification);
        pushRealtime(userId, saved);
    }

    private void pushRealtime(Long userId, Notification notification) {
        if (messagingTemplate == null || userId == null || notification == null) return;
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("id", notification.getId());
            payload.put("title", notification.getTitle());
            payload.put("content", notification.getContent());
            payload.put("type", notification.getType() != null ? notification.getType().name() : null);
            payload.put("linkUrl", notification.getLinkUrl());
            payload.put("isRead", Boolean.TRUE.equals(notification.getIsRead()));
            payload.put("createdAt", notification.getCreatedAt() != null ? notification.getCreatedAt().toString() : java.time.Instant.now().toString());
            messagingTemplate.convertAndSend("/topic/notifications/" + userId, payload);
        } catch (Exception ignored) {
            // Non-blocking WebSocket push
        }
    }

    @Override
    @Transactional
    public void createBatchNotifications(List<User> recipients, String title, String content, NotificationType type, String linkUrl) {
        if (recipients == null || recipients.isEmpty()) return;
        List<Notification> notifications = new java.util.ArrayList<>(recipients.size());
        for (User u : recipients) {
            Notification n = new Notification();
            n.setUser(u);
            n.setTitle(title);
            n.setContent(content);
            n.setType(type);
            n.setLinkUrl(linkUrl);
            notifications.add(n);
        }
        List<Notification> savedList = notificationRepository.saveAll(notifications);
        for (Notification saved : savedList) {
            if (saved.getUser() != null) {
                pushRealtime(saved.getUser().getId(), saved);
            }
        }
    }

    @Override
    @org.springframework.scheduling.annotation.Async
    @Transactional
    public void createBatchNotificationsAsync(List<User> recipients, String title, String content, NotificationType type, String linkUrl) {
        createBatchNotifications(recipients, title, content, type, linkUrl);
    }

    public Map<String, Object> getNotifications(Long userId, Pageable pageable) {
        return getNotifications(userId, pageable, false);
    }

    @Override
    public Map<String, Object> getNotifications(Long userId, Pageable pageable, boolean unreadOnly) {
        Page<Notification> page = unreadOnly
                ? notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(userId, pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(userId);
        
        Map<String, Object> response = new HashMap<>();
        response.put("data", page.getContent());
        response.put("total", page.getTotalElements());
        response.put("unreadCount", unreadCount);
        return response;
    }

    @Transactional
    public void markAsRead(Long id, Long userId) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Notification not found"));
        if (!notification.getUser().getId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Bạn không có quyền truy cập thông báo này");
        }
        notification.setIsRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead(Long userId) {
        List<Notification> unread = notificationRepository.findByUserIdAndIsReadFalse(userId);
        for (Notification n : unread) {
            n.setIsRead(true);
        }
        notificationRepository.saveAll(unread);
    }
}
