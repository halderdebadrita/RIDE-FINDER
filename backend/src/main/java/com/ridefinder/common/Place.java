package com.ridefinder.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A human-readable place plus its coordinates. */
public record Place(@NotBlank @Size(max = 200) String name, @NotNull @Valid LatLng location) {
}
