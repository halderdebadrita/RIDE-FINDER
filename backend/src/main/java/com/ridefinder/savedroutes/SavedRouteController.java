package com.ridefinder.savedroutes;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/saved-routes")
@Tag(name = "Saved routes")
public class SavedRouteController {
    private final SavedRouteService service;

    public SavedRouteController(SavedRouteService service) {
        this.service = service;
    }

    @GetMapping
    public List<SavedRouteService.SavedRouteDto> list(@CurrentUser AuthUser user) {
        return service.list(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SavedRouteService.SavedRouteDto create(@CurrentUser AuthUser user, @Valid @RequestBody SavedRouteService.SavedRouteRequest req) {
        return service.create(user.id(), req);
    }

    @PutMapping("/{id}")
    public SavedRouteService.SavedRouteDto update(@CurrentUser AuthUser user, @PathVariable UUID id,
                                                  @Valid @RequestBody SavedRouteService.SavedRouteRequest req) {
        return service.update(user.id(), id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser AuthUser user, @PathVariable UUID id) {
        service.delete(user.id(), id);
    }
}
