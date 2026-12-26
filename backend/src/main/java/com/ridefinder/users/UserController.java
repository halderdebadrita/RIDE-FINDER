package com.ridefinder.users;

import com.ridefinder.security.AuthUser;
import com.ridefinder.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Users & profiles")
public class UserController {
    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @GetMapping("/users/me")
    public UserDtos.MeDto me(@CurrentUser AuthUser user) {
        return service.me(user.id());
    }

    @PatchMapping("/users/me")
    public UserDtos.MeDto update(@CurrentUser AuthUser user, @Valid @RequestBody UserDtos.UpdateProfileRequest req) {
        return service.update(user.id(), req);
    }

    @PostMapping(value = "/users/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserDtos.MeDto avatar(@CurrentUser AuthUser user, @RequestParam("file") MultipartFile file) {
        return service.uploadAvatar(user.id(), file);
    }

    @GetMapping("/users/me/preferences")
    public UserDtos.PreferencesDto prefs(@CurrentUser AuthUser user) {
        return service.preferences(user.id());
    }

    @PutMapping("/users/me/preferences")
    public UserDtos.PreferencesDto updatePrefs(@CurrentUser AuthUser user, @RequestBody UserDtos.PreferencesDto dto) {
        return service.updatePreferences(user.id(), dto);
    }

    @GetMapping("/users/me/emergency-contacts")
    public List<UserDtos.EmergencyContactDto> contacts(@CurrentUser AuthUser user) {
        return service.emergencyContacts(user.id());
    }

    @PostMapping("/users/me/emergency-contacts")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDtos.EmergencyContactDto addContact(@CurrentUser AuthUser user,
                                                   @Valid @RequestBody UserDtos.EmergencyContactRequest req) {
        return service.addEmergencyContact(user.id(), req);
    }

    @DeleteMapping("/users/me/emergency-contacts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteContact(@CurrentUser AuthUser user, @PathVariable UUID id) {
        service.deleteEmergencyContact(user.id(), id);
    }

    /** Public, privacy-limited profile of another verified student. */
    @GetMapping("/users/{id}")
    public UserDtos.PublicUserDto publicProfile(@PathVariable UUID id) {
        return service.publicProfile(id);
    }

    @GetMapping("/files/avatars/{name}")
    public ResponseEntity<Resource> avatarFile(@PathVariable String name) {
        Path p = service.avatarFile(name);
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(name).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(p));
    }
}
