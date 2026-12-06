package com.placement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Persistent UTC-day counter enforcing a global daily SMS spending ceiling across
 * restarts, spin-downs, and multiple application instances.
 */
@Entity
@Table(name = "sms_daily_usage")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SmsDailyUsage {

    @Id
    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    @Column(name = "sent_count", nullable = false)
    private int sentCount;
}
