package com.hardwarestore.erp.accounting.dto;

import jakarta.validation.constraints.NotNull;

public record ChangeAccountStatusRequest(

        @NotNull
        Boolean active

) {
}
