package com.locallens.backend.service;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.locallens.backend.model.Post;
import com.locallens.backend.repository.PostRepository;

// Finds the map position of each report from its place text, a few reports at a time, in the background.
// OpenStreetMap allows 1 request per second, so this is slow on purpose. Positions are rounded to about 100 m.
@Service
public class GeocodeService {

    private static final Logger log = LoggerFactory.getLogger(GeocodeService.class);
    private static final int MAX_ATTEMPTS = 3;
    private static final int BATCH = 5;

    @Value("${app.geocode.enabled:true}")
    private boolean enabled;

    // OpenStreetMap asks every app to identify itself: set APP_GEOCODE_CONTACT to your email address
    @Value("${app.geocode.contact:locallens-app}")
    private String contact;

    @Autowired
    private PostRepository postRepository;

    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, double[]> cache = new ConcurrentHashMap<>();
    private final RestTemplate http = buildHttp();

    private static RestTemplate buildHttp() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(8000);
        return new RestTemplate(factory);
    }

    @Scheduled(initialDelay = 20000, fixedDelay = 20000)
    public void backfill() {
        if (!enabled) return;

        List<Post> todo = postRepository.findUngeocoded(MAX_ATTEMPTS, PageRequest.of(0, BATCH));
        int located = 0;

        for (Post p : todo) {
            try {
                double[] at = locate(p.getArea());
                if (at != null) {
                    postRepository.setPosition(p.getId(), at[0], at[1]);
                    located++;
                } else {
                    postRepository.countFailedAttempt(p.getId());
                }
            } catch (RestClientException e) {
                log.warn("Map lookup paused (network or service problem), will try again later");
                break;
            } catch (Exception e) {
                postRepository.countFailedAttempt(p.getId());
            }
        }
        if (located > 0) log.info("Located {} report(s) on the map", located);
    }

    private double[] locate(String area) {
        if (area == null || area.isBlank()) return null;

        String key = area.trim().toLowerCase();
        double[] cached = cache.get(key);
        if (cached != null) return cached;

        double[] found = search(area.trim());
        if (found == null && area.contains(",")) {
            found = search(area.substring(area.indexOf(',') + 1).trim());   // try again without the first part
        }
        if (found != null) {
            if (cache.size() > 2000) cache.clear();
            cache.put(key, found);
        }
        return found;
    }

    private double[] search(String query) {
        pause();
        URI uri = UriComponentsBuilder.fromUriString("https://nominatim.openstreetmap.org/search")
            .queryParam("format", "json")
            .queryParam("limit", 1)
            .queryParam("countrycodes", "in")
            .queryParam("q", query)
            .build().encode().toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.set("User-Agent", "LocalLens/1.0 (" + contact + ")");
        headers.set("Accept-Language", "en");

        String body = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class).getBody();
        try {
            JsonNode root = mapper.readTree(body);
            if (root.isArray() && root.size() > 0) {
                double lat = Double.parseDouble(root.get(0).get("lat").asText());
                double lng = Double.parseDouble(root.get(0).get("lon").asText());
                if (GeoUtil.validPoint(lat, lng)) {
                    return new double[] {GeoUtil.round(lat, 3), GeoUtil.round(lng, 3)};
                }
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    private void pause() {
        try {
            Thread.sleep(1100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}