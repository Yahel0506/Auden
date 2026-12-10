package com.music.bitchord.playback.smart

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The web player's engine/loopMix.test.ts, ported: seams, wraps, folds, vocal
 * rejection and the 1-bar fallback. The web's AudioBuffer loudness becomes the
 * analysis's level windows here.
 */
class LoopMixTest {

    /** Loud everywhere except where [quiet] says, at the analyzer's level rate. */
    private fun levels(duration: Double, quiet: List<Pair<Double, Double>> = emptyList()): List<CurveWindow> {
        val frames = (duration * LEVEL_FRAME_RATE).roundToInt()
        val values = FloatArray(frames) { index ->
            val t = index / LEVEL_FRAME_RATE
            if (quiet.any { (a, b) -> t >= a && t < b }) 0f else levelFromRms(0.3).toFloat()
        }
        return listOf(CurveWindow(0.0, LEVEL_FRAME_RATE, values))
    }

    private fun analysis(
        bpm: Double,
        duration: Double,
        vocals: List<CurveWindow> = emptyList(),
        quiet: List<Pair<Double, Double>> = emptyList(),
    ) = TrackAnalysis(
        status = TrackAnalysis.STATUS_READY,
        duration = duration,
        bpm = bpm,
        beatInterval = 60 / bpm,
        beatConfidence = 0.8,
        downbeats = listOf(0.5),
        firstBeat = 0.5,
        vocalWindows = vocals,
        levelWindows = levels(duration, quiet),
    )

    /** A vocal window that is [level] everywhere except [clean] spans. */
    private fun vocals(from: Double, to: Double, level: Float, clean: List<Pair<Double, Double>> = emptyList()): CurveWindow {
        val fps = 10.0
        val values = FloatArray(((to - from) * fps).roundToInt()) { index ->
            val t = from + index / fps
            if (clean.any { (a, b) -> t >= a && t < b }) 0.05f else level
        }
        return CurveWindow(from, fps, values)
    }

    /** Synced lyrics with nothing sung in the searched stretches: every loop is clear. */
    private val clear = emptyList<LoopMix.Span>()

    private fun plan(
        out: TrackAnalysis,
        inn: TrackAnalysis,
        sungOut: List<LoopMix.Span>? = clear,
        sungIn: List<LoopMix.Span>? = clear,
    ) = LoopMix.plan(out, out.duration, inn, inn.duration, 0.0, sungOut, sungIn)

    @Test
    fun loopsWholeBarsOutgoingNearItsEndIncomingAtItsStart() {
        val plan = assertNotNull(plan(analysis(124.0, 200.0), analysis(124.0, 180.0)))
        val bar = 60.0 / 124 * 4
        for (pick in listOf(plan.out, plan.inn)) {
            val bars = (pick.loopStart - 0.5) / bar
            assertTrue(abs(bars - bars.roundToInt()) < 1e-9)
            assertEquals(LoopMix.LOOP_BARS * bar, pick.loopEnd - pick.loopStart, 1e-9)
        }
        assertTrue(plan.out.loopEnd <= 199.5)
        assertTrue(plan.out.loopStart > 200 - 60)
        assertEquals(0.5, plan.inn.loopStart, 1e-9)
    }

    @Test
    fun prefersBarsTheVocalMaskCallsInstrumental() {
        // sung throughout except 150-170 s on the way out and 20-35 s on the way in
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, listOf(150.0 to 170.0))))
        val inn = analysis(120.0, 180.0, listOf(vocals(0.0, 45.0, 0.8f, listOf(20.0 to 35.0))))
        val plan = assertNotNull(plan(out, inn, null, null))
        assertTrue(plan.out.loopStart >= 150)
        assertTrue(plan.out.loopEnd <= 170 + 0.8)
        assertTrue(plan.out.vocal <= LoopMix.MAX_SUNG_SHARE)
        assertTrue(plan.inn.loopStart >= 20)
        assertTrue(plan.inn.loopEnd <= 35 + 0.8)
        assertEquals(LoopMix.Check.MASK, plan.out.checkedBy)
    }

    @Test
    fun skipsAQuietFadeOutForALoopThatGrooves() {
        val out = analysis(120.0, 200.0, quiet = listOf(185.0 to 200.0))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0)))
        assertTrue(plan.out.loopEnd <= 185)
    }

    @Test
    fun rampsAnyTempoGapFoldingToDoubleOrHalfTimeWhenCloser() {
        val near = assertNotNull(plan(analysis(120.0, 200.0), analysis(134.0, 180.0)))
        assertEquals(1.0, near.fold)
        assertEquals(ceil((134.0 - 120) / 2.5).toInt(), near.rampBars)
        // 120 -> 240 is a double time: the ramp is nothing; 240 -> 120 likewise the other way
        val wide = assertNotNull(plan(analysis(120.0, 200.0), analysis(240.0, 180.0)))
        assertEquals(2.0, wide.fold)
        val slow = assertNotNull(plan(analysis(240.0, 200.0), analysis(120.0, 180.0)))
        assertEquals(0.5, slow.fold)
        // the incoming loop can only let go at its own boundary
        for (p in listOf(near, wide, slow)) {
            val inLoopOutBars = LoopMix.LOOP_BARS / p.fold
            assertEquals(0.0, p.totalBars % inLoopOutBars, 1e-9)
        }
    }

    @Test
    fun aWideTempoGapIsRampedFasterInFewerBarsNotGivenUpOnOrDraggedOut() {
        // 104 -> 140 would take the outgoing song more than 12% off its own tempo: left to the blends
        assertNull(plan(analysis(104.0, 200.0), analysis(140.0, 180.0)))
        // 110 -> 122 (11%): a 5 bar ramp in the 12 bars the loops allow
        val wide = assertNotNull(plan(analysis(110.0, 200.0), analysis(122.0, 180.0)))
        assertTrue(wide.totalBars <= LoopMix.MAX_TOTAL_BARS)
        assertEquals(wide.totalBars, wide.enterBars + wide.rampBars + wide.exitBars)
        // 12 BPM apart is a short mix at the usual rate, and left at it
        val near = assertNotNull(plan(analysis(149.0, 200.0), analysis(137.0, 180.0)))
        assertEquals(ceil(12 / LoopMix.MAX_BPM_PER_BAR).toInt(), near.rampBars)
        // 2-bar loops go round four times in the shortest mix, so that is all they get, ramped to suit
        val sung = listOf(LoopMix.Span(100.0, 180.2), LoopMix.Span(185.0, 199.0))
        val short = assertNotNull(plan(analysis(120.0, 200.0), analysis(134.0, 180.0), sung, clear))
        assertEquals(8, short.totalBars)
        // and past what any ramp can carry, a plain transition
        assertNull(plan(analysis(120.0, 200.0), analysis(165.0, 180.0), sung, clear))
    }

    @Test
    fun cutsEachLoopOnDetectedDownbeatsTempoDriftAndAll() {
        // a live-played song: the beat stretches 0.5% over the minute, so a constant grid would miss
        val beats = ArrayList<Double>()
        var t = 140.0
        var beat = 60.0 / 120
        while (t < 199.5) {
            beats += t
            t += beat
            beat *= 1.0002
        }
        val downbeats = beats.filterIndexed { index, _ -> index % 4 == 0 }
        val out = analysis(120.0, 200.0).copy(tailBeats = BeatSide(beats, downbeats, 120.0, 0.9))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0)))
        assertTrue(plan.out.loopStart in downbeats)
        assertTrue(plan.out.loopEnd in downbeats)
        assertEquals(LoopMix.LOOP_BARS, downbeats.indexOf(plan.out.loopEnd) - downbeats.indexOf(plan.out.loopStart))
        // the loop's tempo is its own length over 16 beats
        assertEquals((plan.out.loopEnd - plan.out.loopStart) / 16, plan.out.beatSec, 1e-12)
    }

    @Test
    fun neverCutsOnADownbeatTheModelPutOnTheWrongBeat() {
        val beat = 0.5
        // every bar line at 140 + 2k s, except the one at 190 s, which the model put two beats late
        val downbeats = List(30) { 140 + it * 4 * beat }.map { if (abs(it - 190) < 0.01) 191.0 else it }
        val out = analysis(120.0, 200.0).copy(tailBeats = BeatSide(downbeats, downbeats, 120.0, 0.9))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0)))
        assertTrue(plan.out.loopStart != 191.0 && plan.out.loopEnd != 191.0)
        assertEquals(LoopMix.LOOP_BARS * 4 * beat, plan.out.loopEnd - plan.out.loopStart, 1e-9)
    }

    @Test
    fun clockWrapsOnlyAtLoopEndsAndTheIncomingSongArrivesAtItsOwnSpeed() {
        val plan = assertNotNull(plan(analysis(111.0, 200.0), analysis(120.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        // each beat's position follows from the last at the beat's own rate; a wrap only at a loop end
        for (side in LoopMix.Side.entries) {
            val pick = if (side == LoopMix.Side.OUT) plan.out else plan.inn
            var previous = LoopMix.positionAt(clock, side, 0.0)!!
            // the outgoing deck stops wrapping where it lets go and plays on
            val until = if (side == LoopMix.Side.OUT) clock.outReleaseBeat.coerceAtMost(clock.beats) else clock.beats
            for (k in 1 until until) {
                val position = LoopMix.positionAt(clock, side, clock.beatTimes[k])!!
                val step = if (side == LoopMix.Side.OUT) pick.beatSec else plan.fold * pick.beatSec
                var expected = previous + step
                if (expected >= pick.loopEnd - 1e-9) expected -= pick.loopEnd - pick.loopStart
                assertEquals(expected, position, 1e-6)
                previous = position
            }
        }
        // the ramp ends at the incoming song's own tempo, so its last looped beat plays at rate 1
        val last = clock.beats - 1
        val rate = clock.tempo(last) * plan.fold * plan.inn.beatSec / 60
        assertEquals(1.0, rate, 1e-9)
        // and the unwrapped incoming position at release is a whole number of its loops
        val loops = (clock.inReleasePosition - plan.inn.loopStart) / (plan.inn.loopEnd - plan.inn.loopStart)
        assertEquals(loops.roundToInt().toDouble(), loops, 1e-9)
        assertEquals(plan.inn.loopEnd + (clock.elementAt - clock.releaseAt), clock.elementTrackTime, 1e-9)
        assertTrue(clock.handoffAt > 0 && clock.handoffAt < clock.releaseAt)
    }

    @Test
    fun maskStatsCountsFramesOverTheThresholdAndIsNullWhereTheMaskDoesNotReach() {
        val windows = listOf(vocals(0.0, 10.0, 0.8f, listOf(0.0 to 5.0)))
        assertEquals(0.5, LoopMix.maskStats(windows, 0.0, 10.0)!!.share, 1e-9)
        assertEquals(0.0, LoopMix.maskStats(windows, 0.0, 5.0)!!.share, 1e-9)
        assertNull(LoopMix.maskStats(windows, 8.0, 14.0))
    }

    @Test
    fun theOutgoingLoopRepeatsOnePassFewerAndThenPlaysOnPastItsEnd() {
        // instrumental from 220 to 250 s by the lyrics and the mask, a voice after: room to play on into
        val spans = listOf(LoopMix.Span(100.0, 220.0), LoopMix.Span(250.0, 400.0))
        val out = analysis(111.0, 260.0, listOf(vocals(130.0, 260.0, 0.8f, listOf(130.0 to 250.0))))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0), spans, clear))
        assertTrue(plan.outPlaysOn)
        val clock = LoopMix.Clock(plan)
        val per = plan.out.beats
        val before = kotlin.math.ceil(clock.beats.toDouble() / per).toInt()
        val release = clock.outReleaseBeat
        // never more repeats than before, and a whole number of passes
        assertTrue(release <= clock.beats)
        if (clock.beats > per) {
            assertEquals(0, release % per)
            assertEquals(before - 1, release / per)
            // the last stretch is the song itself continuing past the loop's end, not another repeat
            val after = LoopMix.positionAt(clock, LoopMix.Side.OUT, clock.beatTimes[release] + 0.01)!!
            assertTrue(after >= plan.out.loopEnd - 1e-9)
        }
    }

    @Test
    fun theOutgoingDeckPlaysOnPastItsLoopForAsLongAsNoVoiceComesIn() {
        val inn = analysis(120.0, 180.0)
        // instrumental 220-250 s, a voice after: it plays on up to a moment before the voice, fading over that
        val spans = listOf(LoopMix.Span(100.0, 220.0), LoopMix.Span(250.0, 400.0))
        val clean = analysis(120.0, 260.0, listOf(vocals(130.0, 260.0, 0.8f, listOf(130.0 to 250.0))))
        val plan = assertNotNull(plan(clean, inn, spans, clear))
        assertTrue(plan.outPlaysOn)
        assertTrue(plan.out.loopEnd + plan.outRunOnSec <= 250.0 + LoopMix.LYRIC_LEAD_SEC + LoopMix.RUN_ON_BLEED_SEC + 1e-9)
        assertTrue(plan.outRunOnSec >= LoopMix.MIN_RUN_ON_SEC)
        // a voice at once (the only clear stretch ends where the loop does): it stays on its loop to the end
        val tight = analysis(120.0, 260.0, listOf(vocals(130.0, 260.0, 0.8f, listOf(210.0 to 216.5))))
        val immediate = assertNotNull(plan(tight, inn, null, clear))
        assertTrue(!immediate.outPlaysOn)
        val clock = LoopMix.Clock(immediate)
        assertEquals(clock.beats, clock.outReleaseBeat)
        // not measured is not clear
        assertTrue(!assertNotNull(plan(analysis(120.0, 260.0), inn)).outPlaysOn)
    }

    @Test
    fun positionIsNothingBeforeTheMixAndTheLoopStartOnItsFirstBeat() {
        val plan = assertNotNull(plan(analysis(111.0, 200.0), analysis(120.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        assertNull(LoopMix.positionAt(clock, LoopMix.Side.OUT, -0.1))
        assertEquals(plan.out.loopStart, LoopMix.positionAt(clock, LoopMix.Side.OUT, 0.0)!!, 1e-9)
        assertEquals(plan.inn.loopStart, LoopMix.positionAt(clock, LoopMix.Side.IN, 0.0)!!, 1e-9)
    }

    @Test
    fun positionStaysInsideEachLoopWrappingBackToItsStart() {
        val plan = assertNotNull(plan(analysis(111.0, 200.0), analysis(120.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        var sawWrap = false
        var last = -1.0
        var t = 0.0
        while (t < clock.releaseAt) {
            val out = LoopMix.positionAt(clock, LoopMix.Side.OUT, t)!!
            if (t < clock.beatTimes[clock.outReleaseBeat.coerceAtMost(clock.beats)]) {
                assertTrue(out >= plan.out.loopStart - 1e-9 && out <= plan.out.loopEnd + 1e-9)
                if (out < last - 1) sawWrap = true
            }
            last = out
            val inn = LoopMix.positionAt(clock, LoopMix.Side.IN, t)!!
            assertTrue(inn >= plan.inn.loopStart - 1e-9 && inn <= plan.inn.loopEnd + 1e-9)
            t += 0.05
        }
        assertTrue(sawWrap)
    }

    @Test
    fun theIncomingSongGoesOnFromItsLoopEndInRealTimeAndTheOutgoingOneStops() {
        val plan = assertNotNull(plan(analysis(111.0, 200.0), analysis(120.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        assertNull(LoopMix.positionAt(clock, LoopMix.Side.OUT, clock.releaseAt + 0.1))
        assertEquals(plan.inn.loopEnd, LoopMix.positionAt(clock, LoopMix.Side.IN, clock.releaseAt)!!, 1e-9)
        assertEquals(clock.elementTrackTime, LoopMix.positionAt(clock, LoopMix.Side.IN, clock.elementAt)!!, 1e-9)
    }

    @Test
    fun beatPhaseIsZeroOnEveryScheduledBeat() {
        val plan = assertNotNull(plan(analysis(111.0, 200.0), analysis(120.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        assertEquals(0.0, LoopMix.beatPhaseAt(clock, clock.beatTimes[5])!!, 1e-9)
        val mid = (clock.beatTimes[5] + clock.beatTimes[6]) / 2
        assertEquals(0.5, LoopMix.beatPhaseAt(clock, mid)!!, 1e-9)
        assertNull(LoopMix.beatPhaseAt(clock, -1.0))
    }

    @Test
    fun skipsALoopASyncedLineOverlapsAndOneALineIsStillEndingInto() {
        // out song: sung until 172.2 s, then a line from 189 s; the latest clean 4 bars end before 189
        val sung = listOf(LoopMix.Span(150.0, 172.2), LoopMix.Span(189.0, 199.0))
        val plan = assertNotNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), sung, clear))
        for (span in sung) assertTrue(plan.out.loopStart - 0.3 >= span.end || plan.out.loopEnd <= span.start)
        assertEquals(LoopMix.Check.LYRICS, plan.out.checkedBy)
    }

    @Test
    fun callsASoftVerseSung() {
        // mask 0.3 everywhere but 176-186 s, as Afsos measured
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.3f, listOf(176.0 to 186.0))))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0), null, clear))
        assertTrue(plan.out.loopStart >= 176.5)
        assertTrue(plan.out.loopEnd <= 186)
        assertEquals(LoopMix.Check.MASK, plan.out.checkedBy)
    }

    @Test
    fun fallsBackToA2BarLoopWhenNo4CleanBarsExistAndNeverToASingleBar() {
        // sung everywhere in the search but 180.5-185.0: room for 2 bars (and for one), and no more
        val sung = listOf(LoopMix.Span(100.0, 180.2), LoopMix.Span(185.0, 199.0))
        val plan = assertNotNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), sung, clear))
        assertEquals(2, plan.out.bars)
        assertEquals(2 * 4 * 0.5, plan.out.loopEnd - plan.out.loopStart, 1e-9)
        // room for one bar only: it would go round eight times, so there is no loop mix
        val tight = listOf(LoopMix.Span(100.0, 180.2), LoopMix.Span(182.6, 199.0))
        assertNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), tight, clear))
    }

    @Test
    fun anOpenLinesGuessedTailIsLeftToTheMask() {
        // Line-synced lyrics: a line every 16 s from 140 s, none with an end, so each reads as
        // sung until the next. The mask says the singing stops 1 s into each line.
        val lines = (0 until 4).map { LoopMix.Line((140_000 + it * 16_000).toLong(), null, blank = false) }
        val spans = LoopMix.sungSpans(lines)
        val quiet = (0 until 4).map { (140.0 + it * 16 + 1) to (140.0 + it * 16 + 16) }
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, quiet)))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0), spans, clear))
        assertEquals(LoopMix.Check.LYRICS_AND_MASK, plan.out.checkedBy)
        // and without a mask, the guessed tails still block it
        assertNull(plan(analysis(120.0, 200.0, quiet = listOf(176.0 to 200.0)), analysis(120.0, 180.0), spans, clear))
    }

    @Test
    fun lineSyncedLyricsDoNotVetoALoopTheMaskCallsClean() {
        // A line every 4 s with no end: each one's first 2 s used to be certain, which covered every
        // loop. The mask says the stretch is instrumental, so the loop is taken.
        val lines = (0 until 20).map { LoopMix.Line((120_000 + it * 4_000).toLong(), null, blank = false) }
        val spans = LoopMix.sungSpans(lines)
        val clean = listOf(120.0 to 200.0)
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, clean)))
        val plan = assertNotNull(plan(out, analysis(120.0, 180.0), spans, clear))
        assertEquals(LoopMix.Check.LYRICS_AND_MASK, plan.out.checkedBy)
        // and lines that state their end still veto: sung there, nothing to loop
        val stated = (0 until 20).map { LoopMix.Line((120_000 + it * 4_000).toLong(), (120_000 + it * 4_000 + 3_900).toLong(), blank = false) }
        assertNull(plan(out, analysis(120.0, 180.0), LoopMix.sungSpans(stated), clear))
    }

    @Test
    fun theLyricsAloneNeverVouchForALoopTheMaskHearsSingingOnWhereItTellsStretchesApart() {
        // No synced line anywhere near, but the mask hears a voice all through but two short clear stretches (a chorus left
        // out of the file, an ad-lib): that is a word cut and repeated, so there is no loop.
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, listOf(145.0 to 149.6, 170.0 to 174.6))))
        assertNull(plan(out, analysis(120.0, 180.0), clear, clear))
        // and where the mask has measured it clear, the lyrics finding nothing is confirmed
        val cleared = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, listOf(150.0 to 200.0))))
        assertEquals(LoopMix.Check.LYRICS_AND_MASK, assertNotNull(plan(cleared, analysis(120.0, 180.0), clear, clear)).out.checkedBy)
    }

    @Test
    fun aMaskThatCallsTheWholeStretchSungLeavesItToTheLyrics() {
        // The model hears a voice all through the last minute (a lead guitar taken for one), the lyrics put none after 230 s:
        // the lyrics decide, and the deck may play on into a stretch they too find clear.
        val sungThrough = analysis(120.0, 260.0, listOf(vocals(130.0, 260.0, 0.8f)))
        val spans = listOf(LoopMix.Span(100.0, 230.0))
        val plan = assertNotNull(plan(sungThrough, analysis(120.0, 180.0), spans, clear))
        assertEquals(LoopMix.Check.LYRICS, plan.out.checkedBy)
        assertTrue(plan.outPlaysOn)
        // a line later on cuts what it plays on into short of it
        val late = listOf(LoopMix.Span(100.0, 230.0), LoopMix.Span(257.0, 259.9))
        val capped = assertNotNull(plan(sungThrough, analysis(120.0, 180.0), late, clear))
        assertTrue(capped.out.loopEnd + capped.outRunOnSec <= 257.0 + LoopMix.LYRIC_LEAD_SEC + LoopMix.RUN_ON_BLEED_SEC + 1e-9)
        // with no lyrics to go by, the mask is all there is
        assertNull(plan(sungThrough, analysis(120.0, 180.0), null, clear))
    }

    @Test
    fun theOutgoingLoopPrefersOneThatIsNotLeftIntoAWordTheDeckThenPlaysOnInto() {
        // Instrumental from 170 to 182.6 s, a line after it. Looped as late as possible the deck would let go of its
        // loop into that line and drop it half sung; the loop that leaves room before it is taken instead.
        val sung = listOf(LoopMix.Span(100.0, 170.0), LoopMix.Span(182.6, 199.0))
        val plan = assertNotNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), sung, clear))
        assertTrue(plan.out.loopEnd <= 178.5 + 1e-9, "loop ends at ${plan.out.loopEnd}")
        // the same with the mask in place of the lyrics
        val out = analysis(120.0, 200.0, listOf(vocals(130.0, 200.0, 0.8f, listOf(170.0 to 182.5))))
        assertTrue(assertNotNull(plan(out, analysis(120.0, 180.0), null, clear)).out.loopEnd <= 178.5 + 1e-9)
    }

    @Test
    fun withNoLoopThatLeavesRoomAfterItTheBestOneWithoutIsTakenRatherThanNoMix() {
        // The only instrumental stretch (174.2 to 182.6 s) ends right before a line: no loop has room after it, and a
        // mix with that flaw is better than a plain crossfade.
        val sung = listOf(LoopMix.Span(100.0, 174.1), LoopMix.Span(182.6, 199.0))
        val plan = assertNotNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), sung, clear))
        assertTrue(plan.out.loopEnd <= 182.6)
    }

    @Test
    fun makesNoLoopMixWhenNoBarIsInstrumental() {
        assertNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), listOf(LoopMix.Span(0.0, 200.0)), clear))
    }

    @Test
    fun turnsSyncedLinesIntoPaddedSpansALineWithoutAnEndSungUntilTheNext() {
        val spans = LoopMix.sungSpans(
            listOf(
                LoopMix.Line(10_000, 12_000, blank = false),
                LoopMix.Line(13_000, null, blank = false),
                LoopMix.Line(16_000, null, blank = true),
                LoopMix.Line(20_000, 21_000, blank = false),
            ),
        )
        assertEquals(9.85, spans[0].start, 1e-9)
        assertEquals(12.35, spans[0].end, 1e-9)
        assertEquals(16.35, spans[1].end, 1e-9)
        assertEquals(3, spans.size)
    }

    @Test
    fun musicVideosGetNoLoopMixOnEitherSide() {
        val out = analysis(120.0, 200.0)
        val inn = analysis(120.0, 180.0)
        assertNull(LoopMix.plan(out, 200.0, inn, 180.0, 0.0, clear, clear, outVideo = true))
        assertNull(LoopMix.plan(out, 200.0, inn, 180.0, 0.0, clear, clear, inVideo = true))
    }

    @Test
    fun noMaskAndNoLyricsMeansNoLoop() {
        assertNull(plan(analysis(120.0, 200.0), analysis(120.0, 180.0), null, null))
    }

    @Test
    fun theIncomingDeckRunsAtItsOwnTempoFromTheMomentItComesIn() {
        val plan = assertNotNull(plan(analysis(120.0, 200.0), analysis(132.0, 180.0)))
        val clock = LoopMix.Clock(plan)
        // The tempo is all arrived before the incoming loop starts to rise, and never moves again.
        for (k in clock.rampTo until clock.beats) assertEquals(plan.targetBpm, clock.tempo(k), 1e-9)
        assertTrue(clock.arriveAt < clock.enterEnd && clock.enterEnd <= clock.fullAt && clock.fullAt <= clock.releaseAt)
        // Between two beats of the mix the incoming deck covers one of its own beats in one beat's time: rate 1.
        for (k in clock.rampTo until clock.beats) {
            val deckSeconds = clock.beatTimes[k + 1] - clock.beatTimes[k]
            val songSeconds = clock.inPositionAt(k + 1) - clock.inPositionAt(k)
            assertEquals(1.0, songSeconds / deckSeconds, 1e-9)
        }
    }
}
