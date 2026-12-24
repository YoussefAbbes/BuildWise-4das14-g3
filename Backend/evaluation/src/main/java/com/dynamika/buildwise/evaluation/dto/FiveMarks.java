package com.dynamika.buildwise.evaluation.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

// Une seule contrainte sur la liste entière : l'erreur porte le nom du champ ("marks"), pas celui d'un élément ("marks[2]").
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FiveMarks.Validator.class)
public @interface FiveMarks {
    String message() default "il faut exactement cinq notes entières de 1 à 5";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<FiveMarks, List<?>> {
        @Override
        public boolean isValid(List<?> marks, ConstraintValidatorContext context) {
            return marks != null && marks.size() == 5
                    && marks.stream().allMatch(mark -> mark instanceof Integer n && n >= 1 && n <= 5);
        }
    }
}
