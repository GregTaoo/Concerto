package top.gregtao.concerto.core.util;

import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.tag.FieldKey;
import org.jaudiotagger.tag.KeyNotFoundException;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.images.Artwork;

import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Set;

public class AudioUtil {
    public static String getLocalAudioAuthors(AudioFile file) {
        try {
            Tag tag = file.getTagAndConvertOrCreateDefault();
            // Album artists only stand in for a missing track artist; listing
            // both duplicated names such as "A, A"
            Set<String> authors = new LinkedHashSet<>();
            addArtists(authors, getTagValueOrElse(tag, FieldKey.ARTISTS, ""));
            addArtists(authors, getTagValueOrElse(tag, FieldKey.ARTIST, ""));
            addArtists(authors, getTagValueOrElse(tag, FieldKey.ORIGINAL_ARTIST, ""));
            if (authors.isEmpty()) {
                addArtists(authors, getTagValueOrElse(tag, FieldKey.ALBUM_ARTISTS, ""));
                addArtists(authors, getTagValueOrElse(tag, FieldKey.ALBUM_ARTIST, ""));
            }
            return String.join(", ", authors);
        } catch (Exception e) {
            return "";
        }
    }

    private static void addArtists(Set<String> authors, String value) {
        for (String artist : value.split("[;\u0000]")) {
            String trimmed = artist.trim();
            if (!trimmed.isEmpty()) authors.add(trimmed);
        }
    }

    public static String getLocalAudioLyrics(AudioFile file) {
        try {
            Tag tag = file.getTagAndConvertOrCreateDefault();
            return getTagValueOrElse(tag, FieldKey.LYRICS, "");
        } catch (Exception e) {
            return "";
        }
    }

    public static String getTagValueOrElse(Tag tag, FieldKey key, String orElse) {
        try {
            String value = tag.getFirst(key);
            return value == null || value.isEmpty() ? orElse : value;
        } catch (KeyNotFoundException e) {
            return orElse;
        }
    }

    public static String getCoverAsObjectURL(AudioFile file) {
        Tag tag = file.getTagAndConvertOrCreateDefault();

        try {
            if (tag != null && tag.getFirstArtwork() != null) {
                Artwork artwork = tag.getFirstArtwork();
                if (artwork.isLinked()) {
                    return artwork.getImageUrl();
                } else {
                    byte[] imageData = artwork.getBinaryData();
                    if (imageData == null || imageData.length == 0) {
                        return null;
                    }
                    String mimeType = artwork.getMimeType();
                    if (mimeType == null || mimeType.isBlank()) {
                        mimeType = "image/jpeg";
                    }
                    String base64 = Base64.getEncoder().encodeToString(imageData);
                    return "data:" + mimeType + ";base64," + base64;
                }
            }
        } catch (Exception e) {
            return null;
        }

        return null;
    }
}
