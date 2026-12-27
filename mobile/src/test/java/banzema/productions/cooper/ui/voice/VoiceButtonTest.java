/*
 * COOPER(voice): the button values the dispatch decides on are the player's own.
 * Modified 2026-12-27 for Cooper.
 */
package banzema.productions.cooper.ui.voice;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import banzema.productions.cooper.common.app.models.playback.manager.PlayerUI;

/**
 * Holds {@link VoiceDispatch.Button} to the player it reads.
 *
 * <p>The dispatch decides whether to click a button and which state to hand the click, in plain
 * Java so it can be proved without a player. That is only safe while its three values are the
 * player's: if PlayerUI ever renumbers them, every spoken subscribe and like would flip the wrong
 * way, silently. This test is the wire between the two, and it runs in the release gate.</p>
 */
public class VoiceButtonTest {

    @Test
    public void theValuesAreThePlayersOwn() {
        assertEquals(PlayerUI.BUTTON_OFF, VoiceDispatch.Button.OFF);
        assertEquals(PlayerUI.BUTTON_ON, VoiceDispatch.Button.ON);
        assertEquals(PlayerUI.BUTTON_DISABLED, VoiceDispatch.Button.DISABLED);
    }
}
