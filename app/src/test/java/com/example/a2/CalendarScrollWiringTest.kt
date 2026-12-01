package com.example.a2

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * How the Calendar page is wired to its scrolling month grid (2026-11-28). The page cannot be put on a screen in a unit test, and the grid itself is tested on its own (MonthScrollTest here, PhoneMonthScrollTest in the
 * desktop project), so this reads the source for the one thing that is easy to break without any test noticing: every button that names a month must ASK THE GRID TO SCROLL there (`requestMonth`), not just change
 * the name above it — a name that changes while the weeks stay where they are is exactly what the arrows would do if they were wired to the ViewModel directly.
 */
class CalendarScrollWiringTest {
    private val screen = File("src/main/java/com/example/a2/ui/calendar/CalendarScreen.kt").readText()
    private val viewModel = File("src/main/java/com/example/a2/ui/calendar/CalendarViewModel.kt").readText()

    @Test fun theMonthIsTheScrollingWeeksAndTheSwipeBetweenMonthsIsGone() {
        assertTrue("the page shows the scrolling weeks", "ScrollingWeeks(" in screen)
        assertTrue("and tells the ViewModel which month is in view as it scrolls", "onMonthShown = viewModel::goToMonth" in screen)
        assertTrue("no swipe between months", "monthSwipe" !in screen && "MonthSwipe" !in screen)
        assertTrue("no month sliding in and out", "AnimatedContent" !in screen && "monthSlide" !in screen)
        assertTrue("the old one-month-at-a-time file is gone", !File("src/main/java/com/example/a2/ui/calendar/MonthSwipe.kt").exists())
    }

    @Test fun everyButtonThatNamesAMonthAsksTheGridToScrollThere() {
        assertTrue("the previous arrow", "onPrevious = { requestMonth(displayedMonth.minusMonths(1)) }" in screen)
        assertTrue("the next arrow", "onNext = { requestMonth(displayedMonth.plusMonths(1)) }" in screen)
        assertTrue("Today (and then today's cell flashes)", "requestMonth(YearMonth.from(today), flash = true)" in screen)
        assertTrue("a date picked on the Vitality card", "requestMonth(YearMonth.from(date))" in screen)
        assertTrue("the notification's +", Regex("openLogHabitSignal\\) \\{[^}]*?requestMonth\\(YearMonth\\.from\\(today\\)\\)", RegexOption.DOT_MATCHES_ALL).containsMatchIn(screen))
        // The ViewModel is called directly from one place only: requestMonth itself, which also tells the grid to scroll.
        assertEquals("goToMonth is called only by requestMonth", 1, Regex("viewModel\\.goToMonth\\(").findAll(screen).count())
        assertTrue("and requestMonth starts a new jump each time", "jump = MonthJump(target, jump.nonce + 1)" in screen)
    }

    @Test fun todaysCellFlashesOnlyOnceTheGridHasGotThere() {
        assertTrue("the flash waits for the jump to finish", Regex("onJumpDone = \\{\\s*if \\(flashWhenThere\\) \\{\\s*flashWhenThere = false\\s*flashToday = true", RegexOption.DOT_MATCHES_ALL).containsMatchIn(screen))
        assertTrue("and Today is the only thing that asks for it", Regex("requestMonth\\(.*flash = true").findAll(screen).count() == 1)
    }

    @Test fun theHabitsAndEmojiAreWorkedOutForTheWeeksOnShowNotJustOneMonth() {
        assertEquals("habits and emoji both use the wide range", 2, Regex("gridDataRange\\(month\\)").findAll(viewModel).count())
        assertTrue("the habits are named for what they are", "val habitsInView" in viewModel && "habitsInMonth" !in viewModel)
        assertTrue("the emoji are worked out off the main thread", "flowOn(Dispatchers.Default)" in viewModel)
        assertTrue("there is no month-by-month stepping left in the ViewModel", "goToPreviousMonth" !in viewModel && "goToNextMonth" !in viewModel)
    }

    @Test fun theSkinCareAndTheSupplementsGoByTheCareDayWhichBeginsAtThreeInTheMorning() {
        assertTrue("the skin care half is given the care day", "SkinCareHalf(today = careToday" in screen)
        assertTrue("and so are the supplements", screen.substringAfter("SupplementsDropdown(").take(120).contains("today = careToday"))
        assertTrue("the day selected begins on the care day", "MutableStateFlow(_careToday.value)" in viewModel)
        assertTrue("and follows it when it moves on at 03:00 (unless another day was picked)", "followCareDay(_selectedDate.value, _careToday.value, care)" in viewModel)
        assertTrue("the care day is worked out from the clock, not from the calendar date", "careDayOf(LocalDateTime.now())" in viewModel && "careDayOf(clock)" in viewModel)
    }
}
