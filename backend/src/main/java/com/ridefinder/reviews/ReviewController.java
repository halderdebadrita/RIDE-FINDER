package com.ridefinder.reviews;

import com.ridefinder.common.PageResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Ratings & reviews")
public class ReviewController {
    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @GetMapping("/rides/{rideId}/review-targets")
    public List<ReviewService.ReviewTargetDto> targets(@CurrentUser AuthUser user, @PathVariable UUID rideId) {
        return service.targets(rideId, user.id());
    }

    @PostMapping("/rides/{rideId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewService.ReviewDto create(@CurrentUser AuthUser user, @PathVariable UUID rideId,
                                          @Valid @RequestBody ReviewService.CreateReviewRequest req) {
        return service.create(rideId, user.id(), req);
    }

    @GetMapping("/users/{userId}/reviews")
    public PageResponse<ReviewService.ReviewDto> forUser(@PathVariable UUID userId,
                                                         @RequestParam(defaultValue = "0") int page,
                                                         @RequestParam(defaultValue = "10") int size) {
        return service.forUser(userId, page, size);
    }
}
