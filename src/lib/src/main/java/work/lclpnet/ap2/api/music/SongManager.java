package work.lclpnet.ap2.api.music;

import net.minecraft.resources.Identifier;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public interface SongManager {

    /**
     * Get all songs of a tag. Whether the songs are actually available is only known after loading them.
     * @param tag The id of the song list, e.g. <code>ap2:dance_floor</code>.
     * @return The songs, or an empty set if they could not be fetched.
     */
    CompletableFuture<Set<WeightedSong>> getSongs(Identifier tag);

    /**
     * Get a song by its id.
     * @param songId The song id, e.g. <code>ap2:game/ap2_game</code>.
     * @return The song, or empty if it is not available.
     */
    CompletableFuture<Optional<WeightedSong>> getSong(Identifier songId);
}
