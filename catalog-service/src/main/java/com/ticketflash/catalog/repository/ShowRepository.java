package com.ticketflash.catalog.repository;

import com.ticketflash.catalog.entity.ShowEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShowRepository extends JpaRepository<ShowEvent, Long> {
}
