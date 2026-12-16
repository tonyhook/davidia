package com.addavidia.platform.core.branding;

import java.time.Duration;

import com.addavidia.platform.core.branding.Artwork.Kind;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.WebRequest;

@RestController
class BrandingController {
    private final BrandingService branding;

    BrandingController(BrandingService branding) {
        this.branding = branding;
    }

    @GetMapping({"/favicon.ico", "/favicon.png", "/apple-touch-icon.png",
            "/branding/icon-192.png", "/branding/icon-512.png", "/branding/login.jpg"})
    ResponseEntity<byte[]> asset(HttpServletRequest request, WebRequest web) {
        Kind kind = switch (request.getServletPath()) {
            case "/favicon.ico" -> Kind.FAVICON;
            case "/favicon.png" -> Kind.PNG;
            case "/apple-touch-icon.png" -> Kind.APPLE;
            case "/branding/icon-192.png" -> Kind.SMALL;
            case "/branding/icon-512.png" -> Kind.LARGE;
            case "/branding/login.jpg" -> Kind.LOGIN;
            default -> throw new IllegalArgumentException("Unsupported asset");
        };

        var resource = branding.find(request.getServerName(), kind).orElse(null);
        if (resource == null) {
            return ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build();
        }

        var cache = resource.fallback()
                ? CacheControl.noCache()
                : CacheControl.maxAge(Duration.ofDays(1)).cachePublic();
        String tag = "\"" + resource.digest() + "\"";
        if (web.checkNotModified(tag)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .cacheControl(cache)
                    .eTag(tag)
                    .build();
        }

        byte[] data = HttpMethod.HEAD.matches(request.getMethod())
                ? null
                : resource.content().get();
        return ResponseEntity.ok()
                .cacheControl(cache)
                .eTag(tag)
                .contentLength(resource.length())
                .contentType(kind.mediaType)
                .body(data);
    }
}
