package com.campusfix.observer;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.campusfix.entity.Notification;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.NotificationRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** Observer that turns status changes into in-app notifications for the people concerned. */
@Component
@RequiredArgsConstructor
public class NotificationListener {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @EventListener
    public void onStatusChanged(RequestStatusChangedEvent event) {
        ServiceRequest request = event.request();
        String ref = "#" + request.getId();

        if (event.from() == null) {
            notifyAdmins(request, "New maintenance request",
                    "Request " + ref + " \"" + request.getTitle() + "\" was submitted and needs assignment.");
            return;
        }

        switch (event.to()) {
            case ASSIGNED -> {
                User staff = request.getAssignedStaff();
                notify(staff, request, "New assignment", "You have been assigned request " + ref + ".");
                notify(request.getRequester(), request, "Request assigned",
                        "Your request " + ref + " has been assigned to " + staff.getName() + ".");
            }
            case IN_PROGRESS -> notify(request.getRequester(), request, "Work started",
                    "Request " + ref + " is now IN_PROGRESS.");
            case RESOLVED -> notify(request.getRequester(), request, "Request resolved",
                    "Request " + ref + " has been RESOLVED. Please confirm the resolution.");
            case CLOSED -> notify(request.getAssignedStaff(), request, "Request closed",
                    "Request " + ref + " was confirmed by the requester and is now closed.");
            case SUBMITTED -> notifyAdmins(request, "Request needs reassignment", returnedMessage(event, ref));
            default -> {
                // No notification for other changes
            }
        }
    }

    private String returnedMessage(RequestStatusChangedEvent event, String ref) {
        if (event.from() == RequestStatus.ASSIGNED) {
            return event.actor().getName() + " rejected request " + ref + ": " + event.remarks();
        }
        return "The requester reports that request " + ref + " is not fixed. Please review and reassign.";
    }

    private void notifyAdmins(ServiceRequest request, String title, String message) {
        for (User admin : userRepository.findByRoleNameAndActiveTrue(RoleName.ADMIN)) {
            notify(admin, request, title, message);
        }
    }

    private void notify(User recipient, ServiceRequest request, String title, String message) {
        if (recipient == null) {
            return;
        }
        notificationRepository.save(Notification.builder()
                .user(recipient)
                .request(request)
                .title(title)
                .message(message)
                .build());
    }
}
