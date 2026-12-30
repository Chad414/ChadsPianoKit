package com.chad.pianokit

import org.junit.Assert.*
import org.junit.Test

class SongTransportTest {
    private val song = PianoSong("Test", listOf(
        SongNote(60, 0.0, .5, 80, 0),
        SongNote(64, 0.0, .5, 80, 0),
        SongNote(48, 0.0, .9, 60, 1),
        SongNote(60, 1.0, 1.5, 80, 0),
    ), mapOf(0 to "Right", 1 to "Left"), 1.5)

    @Test fun learnRestartReturnsToExactCheckpointAndWaitsUntilItIsCleared() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        transport.press(60)
        transport.press(64)
        transport.advance(.35, 1.0)
        transport.toggleCheckpoint()
        transport.stepForward()
        assertEquals(1.0, transport.time, 0.0)
        transport.restart()
        transport.advance(2.0, 1.0)
        assertEquals(.35, transport.time, 0.0)
        assertEquals(setOf(60), transport.expected)
        transport.pause()
        transport.resumeLearning()
        assertEquals(.35, transport.time, 0.0)
        transport.press(60)
        assertEquals(1.0, transport.time, 0.0)
        transport.toggleCheckpoint()
        assertNull(transport.checkpoint)
        transport.restart()
        assertEquals(0.0, transport.time, 0.0)
        assertEquals(setOf(60, 64), transport.expected)
    }

    @Test fun checkpointAtAGateClearsPartialAnswersOnReturn() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        transport.toggleCheckpoint()
        transport.press(60)
        transport.restart()
        transport.press(64)
        assertEquals(setOf(60, 64), transport.expected)
        transport.press(60)
        assertTrue(transport.expected.isEmpty())
    }

    @Test fun scoreAndListenRestartFromTheBeginningEvenWithALearnCheckpoint() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        transport.stepForward()
        transport.toggleCheckpoint()
        assertEquals(1.0, transport.checkpoint!!, 0.0)

        transport.switchMode(PlayMode.Along, AlongMode.Score)
        transport.toggle()
        transport.press(60)
        transport.press(64)
        transport.advance(1.0, 1.0)
        transport.restart()
        assertEquals(0.0, transport.time, 0.0)
        assertEquals(0, transport.correct)
        assertFalse(transport.playing)

        transport.switchMode(PlayMode.Listen)
        transport.seek(.5)
        transport.restart()
        assertEquals(0.0, transport.time, 0.0)
        assertEquals(1.0, transport.checkpoint!!, 0.0)
    }

    @Test fun waitsForHeldChordAndLetsOtherTracksSound() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0), AlongMode.Score)
        transport.toggle()
        assertEquals(setOf(60, 64), transport.expected)
        assertTrue(transport.sounding().isEmpty())
        transport.advance(1.0, 1.0)
        assertEquals(0.0, transport.time, 0.0)
        transport.press(61)
        transport.press(60)
        assertEquals(0, transport.correct)
        transport.press(64)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        assertEquals(2, transport.correct)
        assertEquals(1, transport.wrong)
        transport.advance(1.2, 1.0)
        assertEquals(1.0, transport.time, 0.0)
        transport.press(60, touch = true)
        transport.advance(1.0, 1.0)
        assertTrue(transport.finished)
        assertEquals(75, transport.accuracy)
        assertTrue(transport.elapsed >= 3.0)
    }

    @Test fun listeningCanChangeSpeedAndSeekWithoutGating() {
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.25, 2.0)
        assertEquals(.5, transport.time, 0.0)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        transport.seek(.1)
        assertEquals(listOf(60, 64, 48), transport.sounding().map { it.pitch })
        transport.pause()
        assertTrue(transport.sounding().isEmpty())
        transport.restart()
        assertEquals(0.0, transport.time, 0.0)
    }

    @Test fun pressFeedbackDistinguishesWrongNotesFromExpectedAndIgnored() {
        val transport = SongTransport(song)
        transport.toggle()
        assertEquals(SongPress.Ignored, transport.press(61))
        transport.configure(PlayMode.Along, setOf(0), AlongMode.Score)
        transport.toggle()
        assertEquals(SongPress.Wrong, transport.press(61))
        assertEquals(SongPress.Wrong, transport.press(62, touch = true))
        assertEquals(SongPress.Expected, transport.press(60))
        assertEquals(SongPress.Expected, transport.press(64, touch = true))
        assertEquals(2, transport.wrong)
    }

    @Test fun switchingSpeedDuringASustainedNoteDoesNotRetriggerIt() {
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.1, 1.0)
        val sounding = transport.sounding()
        val revision = transport.revision
        transport.advance(.2, .25)
        assertEquals(.15, transport.time, .00001)
        transport.advance(.1, 2.0)
        assertEquals(.35, transport.time, .00001)
        assertEquals(revision, transport.revision)
        val stillSounding = transport.sounding()
        assertEquals(sounding.size, stillSounding.size)
        sounding.zip(stillSounding).forEach { (before, after) -> assertSame(before, after) }
    }

    @Test fun learnSeekChoosesTheUpcomingSelectedHandAndRebuildsAccompaniment() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        assertTrue(transport.learning)
        transport.seek(.25)
        assertEquals(1.0, transport.time, 0.0)
        assertEquals(setOf(60), transport.expected)
        assertTrue(transport.playing)
        assertTrue(transport.sounding().isEmpty())
        transport.advance(.3, 1.0)
        assertEquals(1.0, transport.time, 0.0)
        transport.press(60)
        transport.advance(.2, 1.0)
        assertEquals(1.2, transport.time, .00001)
        assertEquals(0, transport.correct)
        transport.seek(0.0)
        assertEquals(setOf(60, 64), transport.expected)
        assertTrue(transport.sounding().isEmpty())
        transport.press(60)
        transport.press(64)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        transport.configure(PlayMode.Along, setOf(1))
        transport.seek(.75)
        assertEquals(0.0, transport.time, 0.0)
        assertEquals(setOf(48), transport.expected)
        assertTrue(transport.sounding().isEmpty())
        transport.press(48)
        assertEquals(listOf(60, 64), transport.sounding().map { it.pitch })
    }

    @Test fun learnStepsAndSeekingPastLastGateClearPartialAnswersAndClampAtEnds() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        transport.seek(0.0)
        transport.press(64, touch = true)
        assertEquals(setOf(64), transport.touchKeys)
        transport.stepForward()
        assertTrue(transport.touchKeys.isEmpty())
        assertEquals(1.0, transport.time, 0.0)
        assertFalse(transport.canStepForward)
        transport.stepBack()
        assertEquals(setOf(60, 64), transport.expected)
        assertFalse(transport.canStepBack)
        transport.seek(song.duration)
        assertEquals(setOf(60), transport.expected)
        assertFalse(transport.finished)
        transport.press(60)
        transport.advance(1.0, 1.0)
        assertTrue(transport.finished)
        transport.stepBack()
        assertEquals(1.0, transport.time, 0.0)
    }

    @Test fun scoreStartsOverAndCannotSeekOrSkipSteps() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along)
        transport.seek(.7)
        transport.configure(PlayMode.Along, alongMode = AlongMode.Score)
        transport.seek(.7)
        transport.stepForward()
        assertEquals(0.0, transport.time, 0.0)
        assertFalse(transport.playing)
        transport.toggle()
        assertEquals(setOf(48, 60, 64), transport.expected)
    }

    @Test fun switchingBetweenListenAndLearnKeepsPositionAndWaitsAtTheUpcomingStep() {
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.3, 1.0)
        assertTrue(transport.sounding().isNotEmpty())
        transport.switchMode(PlayMode.Along)
        assertEquals(song.tracks.keys, transport.practiceTracks)
        assertEquals(1.0, transport.time, 0.0)
        assertEquals(setOf(60), transport.expected)
        assertTrue(transport.sounding().isEmpty())
        transport.switchMode(PlayMode.Listen)
        assertEquals(1.0, transport.time, 0.0)
        assertFalse(transport.playing)
        assertTrue(transport.sounding().isEmpty())
    }

    @Test fun switchingToLearnAfterTheLastStepDoesNotRewind() {
        val transport = SongTransport(song)
        transport.seek(1.25)
        transport.switchMode(PlayMode.Along)
        assertEquals(1.25, transport.time, 0.0)
        assertTrue(transport.expected.isEmpty())
        assertTrue(transport.playing)
        transport.advance(.25, 1.0)
        assertTrue(transport.finished)
    }

    @Test fun switchingIntoScoreResetsButLeavingScoreKeepsItsPosition() {
        val transport = SongTransport(song)
        transport.seek(.3)
        transport.switchMode(PlayMode.Along)
        transport.switchMode(PlayMode.Along, AlongMode.Score)
        assertEquals(0.0, transport.time, 0.0)
        assertFalse(transport.playing)
        transport.toggle()
        transport.expected.forEach { transport.press(it) }
        transport.advance(.3, 1.0)
        transport.switchMode(PlayMode.Listen)
        assertEquals(.3, transport.time, 0.0)
        assertFalse(transport.playing)
        transport.switchMode(PlayMode.Along)
        assertEquals(0.0, transport.time, 0.0)
        assertFalse(transport.playing)
    }

    @Test fun midiOutputOmitsPracticeAndOverlappingPitchesInLearnAndScore() {
        val practice = SongNote(60, 0.0, 1.0, 80, 0)
        val unison = SongNote(60, 0.0, 1.0, 65, 1, 1)
        val bass = SongNote(48, 0.0, 1.0, 70, 1, 1)
        val transport = SongTransport(PianoSong("Unison", listOf(practice, unison, bass), song.tracks, 1.0))
        for (mode in AlongMode.entries) {
            transport.configure(PlayMode.Along, setOf(0), mode)
            if (mode == AlongMode.Score) transport.toggle()
            assertTrue(transport.sounding().isEmpty())
            assertTrue(transport.midiOutputNotes(transport.sounding(), emptySet()).isEmpty())
            transport.press(60)
            assertEquals(listOf(unison, bass), transport.sounding())
            assertEquals(listOf(bass), transport.midiOutputNotes(transport.sounding(), setOf(60)))
            assertEquals(listOf(unison, bass), transport.midiOutputNotes(transport.sounding(), emptySet()))
            transport.pause()
            assertTrue(transport.midiOutputNotes(transport.sounding(), emptySet()).isEmpty())
        }
        transport.configure(PlayMode.Listen)
        transport.toggle()
        assertEquals(listOf(practice, unison, bass), transport.midiOutputNotes(transport.sounding(), setOf(60)))
    }

    @Test fun earlyChordUsesOnlyFreshPressesWithinTheWindow() {
        val notes = listOf(
            SongNote(60, 1.0, 1.25, 80, 0),
            SongNote(64, 1.0, 1.25, 80, 0),
            SongNote(60, 1.25, 1.5, 80, 0),
        )
        for (mode in AlongMode.entries) {
            val transport = SongTransport(PianoSong("Early", notes, mapOf(0 to "Piano"), 1.5))
            transport.configure(PlayMode.Along, alongMode = mode)
            if (mode == AlongMode.Score) transport.toggle()
            transport.advance(.5, 1.0)
            assertEquals(SongPress.Ignored, transport.press(60))
            transport.advance(.1, 1.0)
            assertEquals(SongPress.Expected, transport.press(60))
            assertEquals(SongPress.Ignored, transport.press(62))
            transport.advance(.2, 1.0)
            assertEquals(SongPress.Expected, transport.press(64))
            transport.advance(.25, 1.0)
            assertEquals(1.0, transport.time, 0.0)
            assertTrue(transport.expected.isEmpty())
            if (mode == AlongMode.Score) assertEquals(2, transport.correct)
            transport.advance(.25, 1.0)
            assertEquals(setOf(60), transport.expected)
        }
    }

    @Test fun accompanimentAlreadyPlayingContinuesWhileSimultaneousAttackWaits() {
        val earlier = SongNote(48, .25, 1.5, 70, 1)
        val practice = SongNote(60, 1.0, 1.5, 80, 0)
        val simultaneous = SongNote(50, 1.0, 1.5, 70, 1)
        val transport = SongTransport(PianoSong("Duet", listOf(earlier, practice, simultaneous), song.tracks, 1.5))
        transport.configure(PlayMode.Along, setOf(0))
        transport.advance(1.0, 1.0)
        transport.advance(.25, 1.0)
        assertEquals(1.0, transport.time, 0.0)
        assertEquals(listOf(earlier), transport.sounding())
        transport.press(60)
        assertEquals(listOf(earlier, simultaneous), transport.sounding())
    }

    @Test fun builtInLearnAccompanimentSendsNoteOffsWhileStillWaiting() {
        val song = builtInSongs.first { it.song.title == "Au clair de la lune" }.song
        val transport = SongTransport(song)
        val output = MidiNoteOutput()
        val messages = mutableListOf<Pair<Int, Int>>()
        val practiceTrack = song.handTracks.getValue(PianoHand.Right)
        val firstStep = song.notes.filter { it.track == practiceTrack }.first().start
        val nextStep = song.notes.first { it.track == practiceTrack && it.start > firstStep }.start
        fun sync() = output.update(transport.midiOutputNotes(transport.sounding(), emptySet())) { key, velocity ->
            messages += key to velocity
        }

        transport.configure(PlayMode.Along, setOf(practiceTrack))
        transport.advance(firstStep, 1.0)
        transport.expected.forEach { transport.press(it) }
        sync()
        transport.advance(nextStep - firstStep, 1.0)
        sync()
        val waitingNotes = transport.sounding()
        assertTrue(waitingNotes.isNotEmpty())
        val expected = transport.expected
        assertTrue(expected.isNotEmpty())
        val revision = transport.revision
        messages.clear()

        transport.advance(waitingNotes.maxOf { it.soundingEnd } - nextStep + .01, 1.0)
        sync()
        assertEquals(nextStep, transport.time, 0.0)
        assertEquals(expected, transport.expected)
        assertTrue(transport.revision > revision)
        assertEquals(waitingNotes.map { it.channel * 128 + it.pitch to 0 }.toSet(), messages.toSet())
    }

    @Test fun waitingCountsTowardExistingNotesButNotTowardGatedAttacks() {
        val earlier = SongNote(48, 0.0, 1.5, 70, 1)
        val practice = SongNote(60, 1.0, 1.5, 80, 0)
        val simultaneous = SongNote(50, 1.0, 2.0, 70, 1)
        val transport = SongTransport(PianoSong("Duet", listOf(earlier, practice, simultaneous), song.tracks, 2.0))
        transport.configure(PlayMode.Along, setOf(0))
        transport.advance(1.0, 1.0)
        transport.advance(.25, 1.0)
        assertEquals(listOf(earlier), transport.sounding())
        transport.press(60)
        assertEquals(listOf(earlier, simultaneous), transport.sounding())
        transport.advance(.25, 1.0)
        assertEquals(listOf(simultaneous), transport.sounding())
        transport.advance(.5, 1.0)
        assertEquals(listOf(simultaneous), transport.sounding())
        transport.advance(.25, 1.0)
        assertTrue(transport.sounding().isEmpty())
    }

    @Test fun learnStartsAndRestartsAutomaticallyAndResumesAfterLifecyclePause() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        assertTrue(transport.playing)
        assertEquals(setOf(60, 64), transport.expected)
        transport.press(60)
        transport.press(64)
        transport.advance(1.0, 1.0)
        transport.pause()
        assertFalse(transport.playing)
        assertTrue(transport.sounding().isEmpty())
        transport.resumeLearning()
        assertTrue(transport.playing)
        assertEquals(1.0, transport.time, 0.0)
        assertEquals(setOf(60), transport.expected)
        transport.restart()
        assertTrue(transport.playing)
        assertEquals(setOf(60, 64), transport.expected)
        transport.configure(PlayMode.Along, alongMode = AlongMode.Score)
        transport.resumeLearning()
        assertFalse(transport.playing)
    }

    @Test fun adjacentSamePitchNotesHaveSeparatePlaybackAttacks() {
        val first = SongNote(60, 0.0, .5, 80, 0)
        val second = SongNote(60, .5, 1.0, 80, 0)
        val transport = SongTransport(PianoSong("Repeat", listOf(first, second), mapOf(0 to "Piano"), 1.0))
        transport.toggle()
        val revision = transport.revision
        assertSame(first, transport.sounding().single())
        transport.advance(.5, 1.0)
        assertTrue(transport.revision > revision)
        assertSame(second, transport.sounding().single())
    }
}
