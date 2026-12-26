package com.ridefinder.requests;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Join requests & seats")
public class RequestController {
    private final RequestService service;

    public RequestController(RequestService service) {
        this.service = service;
    }

    @PostMapping("/rides/{rideId}/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RequestDtos.JoinRequestDto create(@CurrentUser AuthUser user, @PathVariable UUID rideId,
                                             @Valid @RequestBody RequestDtos.CreateJoinRequest req) {
        return service.create(rideId, user.id(), req);
    }

    @GetMapping("/rides/{rideId}/requests")
    public List<RequestDtos.JoinRequestDto> list(@CurrentUser AuthUser user, @PathVariable UUID rideId) {
        return service.forRide(rideId, user.id());
    }

    @PostMapping("/requests/{id}/accept")
    public RequestDtos.JoinRequestDto accept(@CurrentUser AuthUser user, @PathVariable UUID id) {
        return service.accept(id, user.id());
    }

    @PostMapping("/requests/{id}/reject")
    public RequestDtos.JoinRequestDto reject(@CurrentUser AuthUser user, @PathVariable UUID id,
                                             @Valid @RequestBody(required = false) RequestDtos.DecisionRequest req) {
        return service.reject(id, user.id(), req == null ? null : req.note());
    }

    @PostMapping("/requests/{id}/withdraw")
    public RequestDtos.JoinRequestDto withdraw(@CurrentUser AuthUser user, @PathVariable UUID id) {
        return service.withdraw(id, user.id());
    }

    @PostMapping("/rides/{rideId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@CurrentUser AuthUser user, @PathVariable UUID rideId) {
        service.leave(rideId, user.id());
    }
}
