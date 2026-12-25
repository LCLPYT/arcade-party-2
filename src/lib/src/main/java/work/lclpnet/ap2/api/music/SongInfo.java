package work.lclpnet.ap2.api.music;

import org.jetbrains.annotations.Nullable;
import work.lclpnet.notica.api.StereoMode;

import java.util.Optional;

public record SongInfo(String license, SongInfo.Meta meta) {

    public static final SongInfo EMPTY = new SongInfo("", Meta.DEFAULT);

    public Optional<Meta> optMeta() {
        return Optional.ofNullable(meta);
    }

    public SongInfo withMeta(Meta meta) {
        return new SongInfo(license, meta);
    }

    public record Meta(@Nullable String title, @Nullable String author, @Nullable String originalBy,
                       @Nullable String from, Optional<Float> volume, Optional<Integer> startTick,
                       Optional<StereoMode> stereoMode) {

        public static Meta DEFAULT = new Meta(null, null, null, null, Optional.empty(),
                Optional.empty(), Optional.empty());

        public Meta withParent(@Nullable Meta parent) {
            if (parent == null) {
                return this;
            }

            return new Meta(
                    this.title != null ? this.title : parent.title,
                    this.author != null ? this.author : parent.author,
                    this.originalBy != null ? this.originalBy : parent.originalBy,
                    this.from != null ? this.from : parent.from,
                    this.volume.isPresent() ? this.volume : parent.volume,
                    this.startTick.isPresent() ? this.startTick : parent.startTick,
                    this.stereoMode.isPresent() ? this.stereoMode : parent.stereoMode
            );
        }
    }
}
