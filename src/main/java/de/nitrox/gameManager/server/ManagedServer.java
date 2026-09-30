package de.nitrox.gameManager.server;

import java.util.UUID;

/**
 * Represents one running managed server instance.
 */
public final class ManagedServer {

    private static final long NEW_SERVER_GRACE_MS = 5_000;

    private final String id;
    private final String gamemodeKey;
    private final long createdAt;
    private int playerCount;
    private int countdownRemaining;
    private boolean countingDown;
    private boolean inGame;

    public ManagedServer(String gamemodeKey) {
        this(gamemodeKey, gamemodeKey + "-" + UUID.randomUUID().toString().substring(0, 8));
    }

    public ManagedServer(String gamemodeKey, String id) {
        this.id = id;
        this.gamemodeKey = gamemodeKey;
        this.createdAt = System.currentTimeMillis();
        this.playerCount = 0;
        this.countdownRemaining = -1;
        this.countingDown = false;
        this.inGame = false;
    }

    public String id() {
        return id;
    }

    public String gamemodeKey() {
        return gamemodeKey;
    }

    public long createdAt() {
        return createdAt;
    }

    public boolean isNew() {
        return System.currentTimeMillis() - createdAt < NEW_SERVER_GRACE_MS;
    }

    public int playerCount() {
        return playerCount;
    }

    public void playerCount(int count) {
        this.playerCount = Math.max(0, count);
    }

    public int countdownRemaining() {
        return countdownRemaining;
    }

    public void countdownRemaining(int seconds) {
        this.countdownRemaining = seconds;
    }

    public boolean countingDown() {
        return countingDown;
    }

    public void countingDown(boolean countingDown) {
        this.countingDown = countingDown;
    }

    public boolean inGame() {
        return inGame;
    }

    public void inGame(boolean inGame) {
        this.inGame = inGame;
    }

    public void resetCountdown(int totalSeconds) {
        this.countingDown = false;
        this.countdownRemaining = totalSeconds;
    }

    public void startCountdown(int totalSeconds) {
        this.countingDown = true;
        this.countdownRemaining = totalSeconds;
    }

    public boolean tickCountdown() {
        if (!countingDown || countdownRemaining <= 0) {
            return false;
        }
        countdownRemaining--;
        return countdownRemaining <= 0;
    }

    @Override
    public String toString() {
        return "ManagedServer{" + id + "," + gamemodeKey + ",players=" + playerCount + "}";
    }
}
