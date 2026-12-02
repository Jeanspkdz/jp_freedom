# Android sessions use tasks from one focus area

Android study sessions require one or more tasks belonging to the same focus area, with the selection fixed until the timer ends. Allowing tasks from multiple focus areas would require allocating recorded time between subjects; keeping one focus area per session gives the session's time a clear attribution without double counting, while task completion remains independent for each selected task.

New tasks require exactly one focus area. Existing tasks without a focus area are deleted, as explicitly requested for this single-user app; past session records and their attribution are preserved. This change is scoped to Android; Chrome timer behavior remains outside this decision's enforcement scope.

Session setup starts with focus-area selection and then permits selecting one or more open tasks from that area. Switching focus area clears the task selection and explains why. Creating a task within setup preselects the chosen focus area and selects the saved task automatically; starting remains unavailable until at least one valid task is selected.

The task selection and focus area are locked during the session. A task cannot move to another focus area while it belongs to an active session or pending review; moving it afterward does not change historical session attribution.

Ending early requires confirmation while the timer continues running. The confirmation shows elapsed time, remaining time, start time, focus area, and selected tasks, with “End & review” and “Keep studying” actions; only confirmation ends the session and records its actual end timestamp. Sessions preserve their start and actual end timestamps for daily review, including early finishes.

Review presents each selected task with an initially unchecked completion checkbox. Saving completes only checked tasks and records session time once under the session's focus area. The user must finish the current session and save its review before starting another session; the countdown need not reach zero.
