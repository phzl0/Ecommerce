package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EmailConfig;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailConfigRepository extends JpaRepository<EmailConfig, String> {}
