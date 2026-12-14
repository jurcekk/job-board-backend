package com.jobboard.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * The complete list of the user's skills; it replaces the old one. The annotations inside List<...>
 * check every element: an invalid third skill is reported as the field "skills[2]".
 */
public record UpdateSkillsRequest(@NotNull @Size(max = 30) List<@NotBlank @Size(max = 50) String> skills) {
}
