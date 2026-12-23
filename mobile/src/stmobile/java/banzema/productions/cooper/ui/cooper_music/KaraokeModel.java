package banzema.productions.cooper.ui.cooper_music;

/** One worker inference: the complex vocal spectrum of one chunk. */
@FunctionalInterface
public interface KaraokeModel {
    float[] run(float[] input, int frames) throws Exception;
}
