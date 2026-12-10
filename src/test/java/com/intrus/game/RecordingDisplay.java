package com.intrus.game;

import com.intrus.display.GameDisplay;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Affichage qui note ce qu'on lui demande. */
final class RecordingDisplay implements GameDisplay {

    record Title(Set<UUID> to, String title, String subtitle) {}

    record Sound(Set<UUID> to, String key) {}

    record Wheel(Set<UUID> to, String left, String center, String right, boolean last) {}

    final List<Title> titles = new ArrayList<>();
    final List<Sound> sounds = new ArrayList<>();
    final List<Wheel> wheels = new ArrayList<>();
    final List<Boolean> blacks = new ArrayList<>();
    final List<String> countdowns = new ArrayList<>();
    int cleared;
    record ActionBar(Set<UUID> to, String text) {}

    record Highlight(Set<UUID> to, boolean on) {}

    final List<ActionBar> actionBars = new ArrayList<>();
    final List<Set<UUID>> marks = new ArrayList<>();
    int marksCleared;
    final List<Map<UUID, UUID>> accusations = new ArrayList<>();
    int accusationsCleared;
    record Beam(UUID from, Set<UUID> to) {}

    final List<Beam> beams = new ArrayList<>();
    final List<Highlight> highlights = new ArrayList<>();
    final List<Set<UUID>> readies = new ArrayList<>();
    int readyCleared;
    int titlesCleared;
    final List<String> stoppedSounds = new ArrayList<>();

    final List<com.intrus.display.PresenterPose> presenterPoses = new ArrayList<>();
    int presenterCleared;

    @Override
    public void presenter(Collection<UUID> to, com.intrus.display.PresenterPose pose) {
        presenterPoses.add(pose);
    }

    @Override
    public void clearPresenter(Collection<UUID> to) {
        presenterCleared++;
    }

    @Override
    public void beams(UUID from, Collection<UUID> to) {
        beams.add(new Beam(from, Set.copyOf(to)));
    }

    @Override
    public void clearTitle(Collection<UUID> to) {
        titlesCleared++;
    }

    final List<Sound> musics = new ArrayList<>();

    @Override
    public void music(Collection<UUID> to, String key) {
        musics.add(new Sound(Set.copyOf(to), key));
    }

    @Override
    public void stopSound(Collection<UUID> to, String key) {
        stoppedSounds.add(key);
    }
    final List<java.util.Map<UUID, Integer>> scoreUpdates = new ArrayList<>();
    final List<Boolean> scoreVisibility = new ArrayList<>();
    int scoresCleared;

    @Override
    public void scores(java.util.Map<UUID, Integer> points) {
        scoreUpdates.add(java.util.Map.copyOf(points));
    }

    @Override
    public void showScores(boolean on) {
        scoreVisibility.add(on);
    }

    @Override
    public void clearScores() {
        scoresCleared++;
    }

    @Override
    public void title(Collection<UUID> to, String title, String subtitle) {
        titles.add(new Title(Set.copyOf(to), title, subtitle));
    }

    final List<String> wheelResults = new ArrayList<>();

    @Override
    public void wheel(Collection<UUID> to, String left, String center, String right, boolean last, String resultName) {
        if (resultName != null) {
            wheelResults.add(resultName);
        }
        wheel(to, left, center, right, last);
    }

    @Override
    public void wheel(Collection<UUID> to, String left, String center, String right, boolean last) {
        wheels.add(new Wheel(Set.copyOf(to), left, center, right, last));
    }

    @Override
    public void black(Collection<UUID> to, boolean on) {
        blacks.add(on);
    }

    @Override
    public void sound(Collection<UUID> to, String key) {
        sounds.add(new Sound(Set.copyOf(to), key));
    }

    @Override
    public void countdown(Collection<UUID> to, String label, long ticks) {
        countdowns.add(label + ":" + ticks);
    }

    @Override
    public void clearCountdown() {
        cleared++;
    }

    @Override
    public void actionBar(Collection<UUID> to, String message) {
        actionBars.add(new ActionBar(Set.copyOf(to), message));
    }

    @Override
    public void marks(Collection<UUID> players, Set<UUID> done) {
        marks.add(Set.copyOf(done));
    }

    @Override
    public void accusations(Map<UUID, UUID> accusations) {
        this.accusations.add(Map.copyOf(accusations));
    }

    @Override
    public void clearAccusations() {
        accusationsCleared++;
    }

    @Override
    public void clearMarks() {
        marksCleared++;
    }

    @Override
    public void highlight(Collection<UUID> players, boolean on) {
        highlights.add(new Highlight(Set.copyOf(players), on));
    }

    @Override
    public void ready(Collection<UUID> players, Set<UUID> ready) {
        readies.add(Set.copyOf(ready));
    }

    @Override
    public void clearReady() {
        readyCleared++;
    }

    long soundCount(String key) {
        return sounds.stream().filter(s -> s.key().equals(key)).count();
    }
}
