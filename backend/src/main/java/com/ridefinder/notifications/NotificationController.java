package com.ridefinder.notifications;

import com.ridefinder.common.PageResponse;
import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<NotificationService.NotificationDto> list(@CurrentUser AuthUser user,
                                                                  @RequestParam(defaultValue = "false") boolean unread,
                                                                  @RequestParam(defaultValue = "0") int page,
                                                                  @RequestParam(defaultValue = "30") int size) {
        return service.list(user.id(), unread, page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread(@CurrentUser AuthUser user) {
        return Map.of("count", service.unreadCount(user.id()));
    }

    public record ReadRequest(Boolean read) {}

    @PatchMapping("/{id}/read")
    public NotificationService.NotificationDto read(@CurrentUser AuthUser user, @PathVariable UUID id,
                                                    @RequestBody(required = false) ReadRequest body) {
        return service.markRead(user.id(), id, body == null || body.read() == null || body.read());
    }

    @PostMapping("/read-all")
    public Map<String, Integer> readAll(@CurrentUser AuthUser user) {
        return Map.of("updated", service.markAllRead(user.id()));
    }
}
