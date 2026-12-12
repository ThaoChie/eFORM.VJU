package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import vn.edu.drl.backend.dao.NotificationRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.model.Notification;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.NotificationServiceImpl;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private NotificationServiceImpl service;

    @Test
    void createNotification_SuccessAndUserNotFound() {
        User u = new User();
        u.setId(1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(u));
        service.createNotification(1L, "Title", "Body", NotificationType.SYSTEM, "/link");
        verify(notificationRepository).save(any(Notification.class));

        when(userRepository.findById(2L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class,
                () -> service.createNotification(2L, "T", "B", NotificationType.SYSTEM, "/"));
    }

    @Test
    void createBatchNotifications_AndAsync() {
        service.createBatchNotifications(null, "T", "C", NotificationType.SYSTEM, "/");
        service.createBatchNotifications(List.of(), "T", "C", NotificationType.SYSTEM, "/");
        verify(notificationRepository, never()).saveAll(anyList());

        User u1 = new User();
        u1.setId(1L);
        service.createBatchNotificationsAsync(List.of(u1), "T", "C", NotificationType.REMINDER, "/");
        verify(notificationRepository).saveAll(anyList());
    }

    @Test
    void getNotifications_AndMarkAsRead() {
        Notification n = new Notification();
        User u = new User();
        u.setId(1L);
        n.setId(10L);
        n.setUser(u);
        n.setIsRead(false);

        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(eq(1L), any()))
                .thenReturn(new PageImpl<>(List.of(n)));
        when(notificationRepository.countByUserIdAndIsReadFalse(1L)).thenReturn(3L);

        Map<String, Object> res = service.getNotifications(1L, PageRequest.of(0, 10));
        assertEquals(1L, res.get("total"));
        assertEquals(3L, res.get("unreadCount"));

        when(notificationRepository.findById(10L)).thenReturn(Optional.of(n));
        service.markAsRead(10L, 1L);
        assertTrue(n.getIsRead());
        verify(notificationRepository).save(n);

        assertThrows(RuntimeException.class, () -> service.markAsRead(10L, 99L));

        when(notificationRepository.findByUserIdAndIsReadFalse(1L)).thenReturn(List.of(n));
        service.markAllAsRead(1L);
        verify(notificationRepository).saveAll(List.of(n));
    }

    @Test
    void pushRealtime_viaWebSocketWhenTemplatePresent() {
        org.springframework.messaging.simp.SimpMessagingTemplate ws = mock(org.springframework.messaging.simp.SimpMessagingTemplate.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "messagingTemplate", ws);

        User u = new User();
        u.setId(5L);
        when(userRepository.findById(5L)).thenReturn(Optional.of(u));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        service.createNotification(5L, "Title", "Body", vn.edu.drl.backend.enu.NotificationType.SYSTEM, "/student/dashboard");
        verify(ws).convertAndSend(eq("/topic/notifications/5"), any(Map.class));
    }
}
