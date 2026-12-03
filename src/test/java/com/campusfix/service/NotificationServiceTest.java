package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;

import com.campusfix.dto.NotificationResponse;
import com.campusfix.entity.Notification;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.NotificationRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private NotificationService service;

    private User sam;
    private User other;
    private Notification notification;

    private User user(long id, String email) {
        return User.builder().id(id).name("User " + id).email(email).password("HASHED")
                .role(Role.builder().id(1L).name(RoleName.USER).build()).build();
    }

    @BeforeEach
    void setUp() {
        sam = user(1L, "sam@campus.edu");
        other = user(2L, "other@campus.edu");
        notification = Notification.builder().id(5L).user(sam).title("Work started").message("Request #10 ...").build();
        when(userRepository.findByEmail("sam@campus.edu")).thenReturn(Optional.of(sam));
        when(userRepository.findByEmail("other@campus.edu")).thenReturn(Optional.of(other));
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(notification));
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void listReturnsTheUsersNotifications() {
        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(notification));

        List<NotificationResponse> result = service.list("sam@campus.edu", false);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).title()).isEqualTo("Work started");
    }

    @Test
    void listCanReturnOnlyUnreadNotifications() {
        when(notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(1L)).thenReturn(List.of(notification));

        assertThat(service.list("sam@campus.edu", true)).hasSize(1);
        verify(notificationRepository, never()).findByUserIdOrderByCreatedAtDesc(1L);
    }

    @Test
    void unreadCountCountsOnlyTheUsersUnreadNotifications() {
        when(notificationRepository.countByUserIdAndReadFalse(1L)).thenReturn(3L);

        assertThat(service.unreadCount("sam@campus.edu")).isEqualTo(3L);
    }

    @Test
    void markAsReadUpdatesTheNotification() {
        NotificationResponse response = service.markAsRead(5L, "sam@campus.edu");

        assertThat(response.read()).isTrue();
        assertThat(notification.isRead()).isTrue();
    }

    @Test
    void aUserCannotMarkSomeoneElsesNotificationAsRead() {
        assertThatThrownBy(() -> service.markAsRead(5L, "other@campus.edu"))
                .isInstanceOf(AccessDeniedException.class);

        verify(notificationRepository, never()).save(any(Notification.class));
        assertThat(notification.isRead()).isFalse();
    }

    @Test
    void markingAMissingNotificationIsNotFound() {
        assertThatThrownBy(() -> service.markAsRead(99L, "sam@campus.edu"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
