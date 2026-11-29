package vch.uhc.managers.player;

import java.util.ArrayList;

import vch.uhc.models.UHCPlayer;
import vch.uhc.models.UHCTeam;

/**
 * Manages UHC teams and team operations. Handles team creation, deletion, and
 * lookups.
 */
public class TeamManager {

    private final ArrayList<UHCTeam> teams = new ArrayList<>();

    /**
     * Creates a new team with an initial owner.
     *
     * @param owner The player who will lead the team.
     * @param teamName The name of the team.
     * @return The newly created UHCTeam.
     */
    public UHCTeam createTeam(UHCPlayer owner, String teamName) {
        UHCTeam team = new UHCTeam(teamName, owner);
        teams.add(team);
        addPlayer(team, owner);
        return team;
    }

    /**
     * Creates an empty team with no owner.
     *
     * @param teamName The name of the team.
     * @return The newly created UHCTeam.
     */
    public UHCTeam createTeam(String teamName) {
        UHCTeam team = new UHCTeam(teamName, null);
        teams.add(team);
        return team;
    }

    /**
     * Deletes a team from the manager.
     */
    public void deleteTeam(UHCTeam team) {
        teams.remove(team);
        // Members of a deleted team must not keep pointing to it
        for (UHCPlayer member : team.getMembers()) {
            if (member.getTeam() == team) {
                member.setTeam(null);
            }
        }
    }

    public ArrayList<UHCTeam> getTeams() {
        return teams;
    }

    /**
     * Finds a team by its name (case-insensitive).
     *
     * @param name The name to search for.
     * @return The UHCTeam instance, or null if not found.
     */
    public UHCTeam getTeamByName(String name) {
        return teams.stream()
                .filter(team -> team.getName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }

    /**
     * Removes every team and clears the team reference of their members.
     */
    public void clearTeams() {
        for (UHCTeam team : teams) {
            for (UHCPlayer member : team.getMembers()) {
                if (member.getTeam() == team) {
                    member.setTeam(null);
                }
            }
        }
        teams.clear();
    }

    /**
     * Adds a player to a team and updates references. If the player belonged
     * to another team, they are removed from it first. A team without leader
     * gets the new member as leader.
     */
    public void addPlayer(UHCTeam team, UHCPlayer player) {
        UHCTeam previous = player.getTeam();
        if (previous != null && previous != team) {
            removePlayer(previous, player);
        }
        player.setTeam(team);
        team.addMember(player);
        if (team.getLeader() == null) {
            team.setLeader(player);
        }
    }

    /**
     * Checks whether the player is a member of the given team.
     */
    public boolean isMember(UHCTeam team, UHCPlayer player) {
        return team.getMembers().stream().anyMatch(m -> m.getUuid().equals(player.getUuid()));
    }

    /**
     * Removes a player from a team. If the team becomes empty, it is deleted.
     * If the leader leaves, a new one is promoted. Does nothing if the player
     * is not a member of the team.
     */
    public void removePlayer(UHCTeam team, UHCPlayer player) {

        if (!isMember(team, player)) {
            return;
        }

        if (player.getTeam() == team) {
            player.setTeam(null);
        }
        team.removeMember(player);

        if (team.getMembers().isEmpty()) {
            deleteTeam(team);
            return;
        }

        if (team.getLeader() == null || team.getLeader().getUuid().equals(player.getUuid())) {
            team.setLeader(team.getMembers().get(0));
        }

    }

    /**
     * Returns the first "Team N" name that is not already taken.
     */
    public String nextTeamName() {
        int index = teams.size() + 1;
        while (getTeamByName("Team " + index) != null) {
            index++;
        }
        return "Team " + index;
    }

    public void renameTeam(UHCTeam team, String newName) {
        team.setName(newName);
    }

    /**
     * Checks if two players are eligible to join the same team. Prevents
     * self-teaming or teaming with current teammates.
     */
    public boolean canPlayersJoinTeam(UHCPlayer p1, UHCPlayer p2) {
        return !p1.getUuid().equals(p2.getUuid())
                && (p1.getTeam() == null || !p1.getTeam().equals(p2.getTeam()));
    }

}
