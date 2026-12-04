package org.telegram.ui.bots;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The bot menu button's title layout is as wide as its text, so an RTL title isn't pushed out of the button. */
@RunWith(RobolectricTestRunner.class)
@Config(application = android.app.Application.class, sdk = 28)
public class BotMenuTitleWidthTest {

    @Test
    public void layoutFitsTheTitleNotTheScreen() {
        // "فروشگاه" measured at ~58.3px on a 1080px screen: a 59px layout, not 648px (60% of the screen)
        assertEquals(59, BotCommandsMenuView.fittedLayoutWidth(58.3f, 648));
        assertEquals(40, BotCommandsMenuView.fittedLayoutWidth(40f, 648));
    }

    @Test
    public void longTitlesStopAtTheCapAndEmptyOnesStayValid() {
        assertEquals(648, BotCommandsMenuView.fittedLayoutWidth(900f, 648));
        assertEquals(1, BotCommandsMenuView.fittedLayoutWidth(0f, 648));
        assertEquals(1, BotCommandsMenuView.fittedLayoutWidth(Float.NaN, 648));
    }
}
