package com.dynamika.buildwise.identity.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record PasswordForgotRequest(@Schema(example = "nadia@example.com") @Email @NotBlank String email) {}
