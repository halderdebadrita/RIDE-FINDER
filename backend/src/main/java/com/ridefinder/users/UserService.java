package com.ridefinder.users;

import com.ridefinder.common.ApiException;
import com.ridefinder.common.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class UserService {
    private static final Map<String, String> IMAGE_TYPES = Map.of("image/jpeg", "jpg", "image/png", "png", "image/webp", "webp");
    private static final int MAX_EMERGENCY_CONTACTS = 3;

    private final UserRepository users;
    private final UserPreferencesRepository preferences;
    private final EmergencyContactRepository contacts;
    private final UserMapper mapper;
    private final Path avatarDir;

    public UserService(UserRepository users, UserPreferencesRepository preferences, EmergencyContactRepository contacts,
                       UserMapper mapper, AppProperties props) {
        this.users = users;
        this.preferences = preferences;
        this.contacts = contacts;
        this.mapper = mapper;
        this.avatarDir = Path.of(props.uploadsDir(), "avatars").toAbsolutePath().normalize();
    }

    public User require(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }

    @Transactional(readOnly = true)
    public UserDtos.MeDto me(UUID id) {
        return mapper.toMe(require(id));
    }

    @Transactional
    public UserDtos.MeDto update(UUID id, UserDtos.UpdateProfileRequest req) {
        User u = require(id);
        if (req.fullName() != null) u.setFullName(req.fullName().trim());
        if (req.department() != null) u.setDepartment(req.department().trim());
        if (req.yearOfStudy() != null) u.setYearOfStudy(req.yearOfStudy());
        if (req.gender() != null) u.setGender(req.gender());
        if (req.phone() != null) u.setPhone(req.phone().isBlank() ? null : req.phone().trim());
        if (req.bio() != null) u.setBio(req.bio().isBlank() ? null : req.bio().trim());
        if (req.contactPreference() != null) u.setContactPreference(req.contactPreference());
        if (Boolean.TRUE.equals(req.onboarded())) u.setOnboarded(true);
        return mapper.toMe(u);
    }

    @Transactional(readOnly = true)
    public UserDtos.PublicUserDto publicProfile(UUID id) {
        return mapper.toPublic(require(id));
    }

    @Transactional
    public UserDtos.PreferencesDto preferences(UUID userId) {
        return mapper.toDto(prefsFor(userId));
    }

    public UserPreferences prefsFor(UUID userId) {
        return preferences.findById(userId).orElseGet(() -> preferences.save(new UserPreferences(userId)));
    }

    @Transactional
    public UserDtos.PreferencesDto updatePreferences(UUID userId, UserDtos.PreferencesDto dto) {
        UserPreferences p = prefsFor(userId);
        p.setEmailNotifications(dto.emailNotifications());
        p.setRideAlerts(dto.rideAlerts());
        p.setChatEmailNotifications(dto.chatEmailNotifications());
        p.setSharePhoneWithParticipants(dto.sharePhoneWithParticipants());
        p.setWomenOnlyDefault(dto.womenOnlyDefault());
        return mapper.toDto(p);
    }

    @Transactional(readOnly = true)
    public List<UserDtos.EmergencyContactDto> emergencyContacts(UUID userId) {
        return contacts.findByUserIdOrderByCreatedAt(userId).stream().map(mapper::toDto).toList();
    }

    @Transactional
    public UserDtos.EmergencyContactDto addEmergencyContact(UUID userId, UserDtos.EmergencyContactRequest req) {
        if (contacts.countByUserId(userId) >= MAX_EMERGENCY_CONTACTS) {
            throw ApiException.badRequest("LIMIT_REACHED", "You can save up to " + MAX_EMERGENCY_CONTACTS + " emergency contacts");
        }
        EmergencyContact c = new EmergencyContact();
        c.setUserId(userId);
        c.setName(req.name().trim());
        c.setPhone(req.phone().trim());
        c.setRelationship(req.relationship());
        return mapper.toDto(contacts.save(c));
    }

    @Transactional
    public void deleteEmergencyContact(UUID userId, UUID contactId) {
        EmergencyContact c = contacts.findById(contactId).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Emergency contact"));
        contacts.delete(c);
    }

    @Transactional
    public UserDtos.MeDto uploadAvatar(UUID userId, MultipartFile file) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("FILE_REQUIRED", "Choose an image to upload");
        if (file.getSize() > 2L * 1024 * 1024) throw ApiException.badRequest("FILE_TOO_LARGE", "Photos must be under 2 MB");
        String ext = IMAGE_TYPES.get(file.getContentType());
        if (ext == null) throw ApiException.badRequest("UNSUPPORTED_FILE", "Use a JPG, PNG or WebP image");
        try (InputStream in = file.getInputStream()) {
            byte[] head = in.readNBytes(12);
            if (!looksLikeImage(head)) throw ApiException.badRequest("UNSUPPORTED_FILE", "That file is not a valid image");
        } catch (IOException e) {
            throw ApiException.badRequest("UPLOAD_FAILED", "Could not read the file");
        }
        User u = require(userId);
        String name = UUID.randomUUID() + "." + ext;
        try {
            Files.createDirectories(avatarDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, avatarDir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            if (u.getAvatarPath() != null) Files.deleteIfExists(avatarDir.resolve(u.getAvatarPath()));
        } catch (IOException e) {
            throw new IllegalStateException("Could not store avatar", e);
        }
        u.setAvatarPath(name);
        return mapper.toMe(u);
    }

    public Path avatarFile(String name) {
        if (!name.matches("^[0-9a-f-]{36}\\.(jpg|png|webp)$")) throw ApiException.notFound("File");
        Path p = avatarDir.resolve(name).normalize();
        if (!p.startsWith(avatarDir) || !Files.exists(p)) throw ApiException.notFound("File");
        return p;
    }

    private static boolean looksLikeImage(byte[] h) {
        if (h.length < 4) return false;
        boolean jpg = (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8;
        boolean png = (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
        boolean webp = h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F' && h[8] == 'W' && h[9] == 'E';
        return jpg || png || webp;
    }
}
