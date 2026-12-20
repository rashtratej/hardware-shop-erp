
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.PaymentMethod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentMethodRepository
        extends JpaRepository<PaymentMethod, UUID> {

    Optional<PaymentMethod> findByMethodCode(String methodCode);

    List<PaymentMethod> findByActiveTrueOrderByMethodNameAsc();

    boolean existsByMethodCode(String methodCode);
}
