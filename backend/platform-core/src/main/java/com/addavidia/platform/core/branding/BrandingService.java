package com.addavidia.platform.core.branding;

import java.util.Optional;
import java.util.function.Supplier;

import com.addavidia.platform.core.branding.Artwork.Kind;
import com.addavidia.platform.core.entry.Entry;
import com.addavidia.platform.core.entry.EntryResolver;
import org.springframework.stereotype.Service;

@Service
class BrandingService {
    private final EntryResolver entries;
    private final BrandingRepository assets;

    BrandingService(EntryResolver entries, BrandingRepository assets) {
        this.entries = entries;
        this.assets = assets;
    }

    // HEAD and conditional requests can be served without loading the BLOB.
    record Resource(String digest, int length, boolean fallback, Supplier<byte[]> content) {
    }

    Optional<Resource> find(String host, Kind kind) {
        return entries.resolve(host).flatMap(entry -> {
            var asset = findAsset(entry.entryId(), kind, false);
            if (asset.isPresent() || entry instanceof Entry.Core) {
                return asset;
            }

            return entries.core().flatMap(core -> findAsset(core.entryId(), kind, true));
        });
    }

    private Optional<Resource> findAsset(long entryId, Kind kind, boolean fallback) {
        var metadata = assets.findMetadata(entryId, kind);
        return metadata.map(meta -> {
            Supplier<byte[]> content = () -> assets.loadContent(entryId, kind, meta.digest());
            return new Resource(meta.digest(), meta.length(), fallback, content);
        });
    }
}
