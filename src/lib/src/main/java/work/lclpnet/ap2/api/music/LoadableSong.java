package work.lclpnet.ap2.api.music;

import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

public interface LoadableSong {

    /**
     * Loads the song asynchronously.
     * @return The song. Completes exceptionally if the song could not be loaded.
     */
    CompletableFuture<ConfiguredSong> load(SongCache cache, Logger logger);

    Identifier getId();

    float getWeight();

    /**
     * @return The tick at which the song starts, as far as it is known without loading the song.
     */
    int getStartTick();
}
