package com.ridefinder.users;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper(componentModel = "spring")
public interface UserMapper {
    String AVATAR_BASE = "/api/v1/files/avatars/";

    @Mapping(target = "avatarUrl", source = "avatarPath", qualifiedByName = "avatarUrl")
    @Mapping(target = "rating", expression = "java(user.averageRating())")
    UserDtos.MeDto toMe(User user);

    @Mapping(target = "avatarUrl", source = "avatarPath", qualifiedByName = "avatarUrl")
    @Mapping(target = "rating", expression = "java(user.averageRating())")
    @Mapping(target = "reliability", expression = "java(Math.round(user.reliability() * 100) / 100.0)")
    @Mapping(target = "memberSince", source = "createdAt")
    UserDtos.PublicUserDto toPublic(User user);

    UserDtos.PreferencesDto toDto(UserPreferences prefs);

    UserDtos.EmergencyContactDto toDto(EmergencyContact contact);

    @Named("avatarUrl")
    default String avatarUrl(String path) {
        return path == null ? null : AVATAR_BASE + path;
    }
}
