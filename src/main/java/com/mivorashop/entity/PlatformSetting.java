package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "platform_settings")
public class PlatformSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(name = "setting_key", nullable = false, unique = true, length = 100)
    public String settingKey;

    @Column(name = "setting_value", length = 2000)
    public String settingValue;

    public Long updatedBy;

    public LocalDateTime updatedAt = LocalDateTime.now();

    public PlatformSetting() {}

    public PlatformSetting(String settingKey, String settingValue, Long updatedBy) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }
}
