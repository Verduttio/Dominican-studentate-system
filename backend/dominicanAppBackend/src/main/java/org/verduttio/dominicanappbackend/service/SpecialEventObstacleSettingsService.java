package org.verduttio.dominicanappbackend.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.verduttio.dominicanappbackend.domain.GlobalSettings;
import org.verduttio.dominicanappbackend.dto.specialevent.SpecialEventObstacleSettingsDTO;
import org.verduttio.dominicanappbackend.repository.GlobalSettingsRepository;
import org.verduttio.dominicanappbackend.repository.SpecialEventRepository;
import org.verduttio.dominicanappbackend.security.SecurityUtils;

@Service
public class SpecialEventObstacleSettingsService {

    private static final String VISIBILITY_KEY = "se_obstacle_visibility";
    private static final String LEGEND_KEY = "se_obstacle_legend";

    private final GlobalSettingsRepository globalSettingsRepository;
    private final SpecialEventRepository specialEventRepository;

    public SpecialEventObstacleSettingsService(
            GlobalSettingsRepository globalSettingsRepository,
            SpecialEventRepository specialEventRepository
    ) {
        this.globalSettingsRepository = globalSettingsRepository;
        this.specialEventRepository = specialEventRepository;
    }

    @Transactional(readOnly = true)
    public SpecialEventObstacleSettingsDTO getSettings() {
        String visibility = getSettingValue(VISIBILITY_KEY, "-1");
        String legend = getSettingValue(LEGEND_KEY, "");

        Long visibleEventId;
        try {
            visibleEventId = Long.parseLong(visibility);
        } catch (NumberFormatException e) {
            visibleEventId = -1L;
        }

        return new SpecialEventObstacleSettingsDTO(visibleEventId, legend);
    }

    @Transactional
    public void updateVisibility(Long specialEventId) {
        requireAdmin();
        if (specialEventId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "ID wydarzenia jest wymagane"
            );
        }

        if (specialEventId < -1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowe ID wydarzenia"
            );
        }

        if (specialEventId > 0 && !specialEventRepository.existsById(specialEventId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Nie znaleziono wydarzenia specjalnego"
            );
        }

        saveSetting(VISIBILITY_KEY, specialEventId.toString());
    }

    @Transactional
    public void updateLegend(String legend) {
        requireAdmin();
        if (legend == null || legend.length() > 255) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Legenda może mieć maksymalnie 255 znaków"
            );
        }

        saveSetting(LEGEND_KEY, legend);
    }

    private String getSettingValue(String key, String defaultValue) {
        return globalSettingsRepository.findByKey(key)
                .map(GlobalSettings::getValue)
                .orElse(defaultValue);
    }

    private void saveSetting(String key, String value) {
        GlobalSettings setting = globalSettingsRepository.findByKey(key)
                .orElseGet(() -> new GlobalSettings(key, value));

        setting.setValue(value);
        globalSettingsRepository.save(setting);
    }

    private void requireAdmin() {
        if (!SecurityUtils.userHasRoleAdmin()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    SecurityUtils.ACCESS_DENIED_MESSAGE
            );
        }
    }
}