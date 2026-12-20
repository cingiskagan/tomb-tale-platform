package com.tombtale.serviceinventory.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A stat's value in a template's base stats or a set's bonus. The cap keeps every total of them within an int.
 */
@NotNull(message = "a stat needs a value")
@PositiveOrZero(message = "a stat's value must not be negative")
@Max(value = 10_000, message = "a stat's value is at most 10000")
@Constraint(validatedBy = {})
@Documented
@Target(ElementType.TYPE_USE)
@Retention(RetentionPolicy.RUNTIME)
public @interface StatValue {

    /** @return unused, because each rule above has its own message */
    String message() default "";

    /** @return the validation groups, none by default */
    Class<?>[] groups() default {};

    /** @return the payload, none by default */
    Class<? extends Payload>[] payload() default {};
}
