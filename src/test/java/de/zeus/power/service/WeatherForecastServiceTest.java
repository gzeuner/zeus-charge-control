package de.zeus.power.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WeatherForecastServiceTest {
    @Test void cloudCoverDefersUntilTheNextSunnyHour() {
        long now = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli();
        withDaytime(() -> {
            var weather = forecast(now, "90,10,10,10,10,10", "400,400,400,400,400,400");
            assertEquals(Optional.of(now + 3_600_000), weather.findSunnySlot(now, now + 7_200_000));
        });
    }

    @Test void clearCloudCoverWithOnlyWeakRadiationDoesNotJustifyWaiting() {
        long now = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli();
        withDaytime(() -> assertTrue(forecast(now, "10,10,10,10,10,10", "20,20,20,20,20,20")
                .findSunnySlot(now, now + 7_200_000).isEmpty()));
    }

    @Test void currentSunnyHourIsIncludedInsteadOfAlwaysWaitingForTheNextHour() {
        long hour = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli();
        long now = hour + 900_000;
        withDaytime(() -> assertEquals(Optional.of(now), forecast(hour, "10,10,10,10,10,10", "400,400,400,400,400,400")
                .findSunnySlot(now, now + 3_600_000)));
    }

    private WeatherForecastService forecast(long now, String cover, String radiation) {
        var weather = new WeatherForecastService();
        var http = mock(RestTemplate.class);
        ReflectionTestUtils.setField(weather, "restTemplate", http);
        ReflectionTestUtils.setField(weather, "baseUrl", "http://forecast.test");
        ReflectionTestUtils.setField(weather, "hourlyParams", "cloudcover");
        ReflectionTestUtils.setField(weather, "lookaheadHours", 2);
        ReflectionTestUtils.setField(weather, "latitudeConfig", "40.0");
        ReflectionTestUtils.setField(weather, "longitudeConfig", "10.0");
        ReflectionTestUtils.setField(weather, "enabled", true);
        ReflectionTestUtils.setField(weather, "sunnyThresholdPct", 40);
        var times = LongStream.range(0, 6).map(i -> now / 1000 + i * 3600).boxed().toList();
        when(http.getForObject(any(URI.class), eq(String.class))).thenReturn(
                "{\"hourly\":{\"time\":" + times + ",\"cloud_cover\":[" + cover + "],\"shortwave_radiation\":[" + radiation + "]}}");
        return weather;
    }

    private void withDaytime(Runnable action) {
        int start = de.zeus.power.util.NightConfig.getNightStartHour();
        int end = de.zeus.power.util.NightConfig.getNightEndHour();
        try { de.zeus.power.util.NightConfig.updateNightHours(22, 6); action.run(); }
        finally { de.zeus.power.util.NightConfig.updateNightHours(start, end); }
    }
    @Test void reusesCompleteForecastThroughBriefOutageAndExpiresStaleData() {
        var weather = new WeatherForecastService();
        var http = mock(RestTemplate.class);
        ReflectionTestUtils.setField(weather, "restTemplate", http);
        ReflectionTestUtils.setField(weather, "baseUrl", "http://forecast.test");
        ReflectionTestUtils.setField(weather, "hourlyParams", "cloudcover");
        ReflectionTestUtils.setField(weather, "lookaheadHours", 2);
        ReflectionTestUtils.setField(weather, "latitudeConfig", "40.0");
        ReflectionTestUtils.setField(weather, "longitudeConfig", "10.0");
        ReflectionTestUtils.setField(weather, "enabled", true);
        long now = Instant.parse("2026-07-01T10:00:00Z").toEpochMilli();
        var times = LongStream.range(0, 6).map(i -> now / 1000 + i * 3600).boxed().toList();
        String json = """
                {"hourly":{"time":%s,"cloud_cover":[10,10,10,10,10,10],"shortwave_radiation":[400,400,400,400,400,400]}}
                """.formatted(times);
        when(http.getForObject(any(URI.class), eq(String.class))).thenReturn(json)
                .thenThrow(new ResourceAccessException("offline"));
        assertEquals(Optional.of(53), weather.previewGridTarget(now, 70, 20, 10000, 4, 350));
        assertEquals(1200.0, weather.expectedPvWatts(now, 4).orElseThrow(), 0.1);
        var slices = weather.expectedPvIntervals(now, 4).orElseThrow();
        assertEquals(2, slices.size());
        assertEquals(now, slices.getFirst().start());
        assertEquals(now + 3_600_000L, slices.getFirst().end());
        assertEquals(1200.0, slices.getFirst().watts(), 0.1);
        assertEquals(1200.0, slices.get(1).watts(), 0.1);
        assertEquals(Optional.of(53), weather.previewGridTarget(now + 3_600_000, 70, 20, 10000, 4, 350));
        assertTrue(weather.previewGridTarget(now + 14_400_000, 70, 20, 10000, 4, 350).isEmpty());
    }

    @Test void disablesForecastWhenCoordinatesAreMissing() {
        var weather = new WeatherForecastService();
        var http = mock(RestTemplate.class);
        ReflectionTestUtils.setField(weather, "restTemplate", http);
        ReflectionTestUtils.setField(weather, "enabled", true);
        ReflectionTestUtils.setField(weather, "latitudeConfig", "");
        ReflectionTestUtils.setField(weather, "longitudeConfig", "");

        assertFalse(weather.isEnabled());
        assertTrue(weather.findSunnySlot(1_800_000, 7_200_000).isEmpty());
        verifyNoInteractions(http);
    }
}
