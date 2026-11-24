# Android tasks and study timer sessions

## Problem Statement

The Android study timer records time but cannot associate sessions with reusable concrete tasks or show time spent on each task across sessions. Its post-timer form also conflates session outcome with task completion, and rest starts without an explicit choice or start notification.

## Solution

Give Android users a Tasks screen and an optional task picker during timer setup. A session keeps its selected task, records actual study time, and ends with optional notes and an explicit task-completion action. After saving notes, the user chooses whether to start or skip rest. Rest announces its start and end.

## User Stories

1. As an Android user, I want to open Tasks from the main screen, so that I can prepare work before starting a timer.
2. As an Android user, I want to create a task with a title and optional description, so that I can define concrete work quickly.
3. As an Android user, I want to create a task in the timer picker, so that I can begin new work directly from setup.
4. As an Android user, I want No task selected by default, so that I can study without planning a task.
5. As an Android user, I want to select one open task before starting, so that the session records what I worked on.
6. As an Android user, I want the task fixed for a running session, so that changing work means ending it and starting a new session.
7. As an Android user, I want actual time counted when I stop early, so that the task total reflects work done.
8. As an Android user, I want ending a session to leave its task open, so that work can span multiple sessions.
9. As an Android user, I want to see my selected task on the post-timer screen, so that I need not retype it.
10. As an Android user, I want optional post-timer notes, so that I can capture progress without being forced to write.
11. As an Android user, I want to mark a linked task complete from that screen, so that completion is my explicit choice.
12. As an Android user, I want the Finished/Not finished question removed, so that session outcome does not imply task completion.
13. As an Android user, I want No task sessions in daily history with duration and optional notes, so that unplanned study is counted.
14. As an Android user, I want to choose Start rest or Skip rest after saving notes, so that rest begins only with my consent.
15. As an Android user, I want Skip rest to return to the main screen and permit another timer, so that I can continue studying.
16. As an Android user, I want rest start and end notifications, so that I know when the countdown changes state.
17. As an Android user, I want to end rest early without entering my next activity, so that I can resume promptly.
18. As an Android user, I want open and completed task sections with time totals, so that I can see current and finished work.
19. As an Android user, I want to rename, complete, and reopen tasks, so that the list reflects my work.
20. As an Android user, I want renamed task names reflected in linked history, so that history shows the current title.
21. As an Android user, I want completed tasks absent from the timer picker until reopened, so that I choose current work.
22. As an Android user, I want to archive and restore tasks without losing time or sessions, so that old work does not clutter my list.
23. As an Android user, I want task details with description, total time, and linked sessions' dates, durations, and notes, so that I can inspect progress.
24. As an Android user, I want all linked time counted even after completion or archive, so that totals remain accurate.
25. As an Android user, I want tasks usable offline, so that tracking works without connectivity.
26. As an existing user, I want old session names and times preserved, so that the new feature does not rewrite history.
27. As an Android user, I want focus areas independent from tasks, so that broad study summaries keep working.

## Implementation Decisions

- A task is a stable, reusable entity with title, optional description, Open or Completed state, and independent archive state. It differs from a focus area and planned block.
- Add Android Tasks list and detail screens, quick creation in the timer picker, and an optional task association on each session. No task is the default for each timer. Once started, the association cannot change.
- Picker eligibility is Open and unarchived. Archive retains the task and its history; restoration and reopening are explicit.
- Sum actual elapsed duration across all linked sessions. Resolve names for linked history from the current task title, so rename updates past displays without rewriting old time.
- Start with an empty task catalog. Preserve old free-text activity names and durations; do not convert them to tasks.
- Store tasks locally for offline use and preserve task associations through existing session persistence. Adapt shared session transport as required for data integrity, without adding a browser task interface.
- Keep post-timer review with optional notes and optional Mark task complete. Remove its activity-name requirement for No task and its Finished/Not finished control. A selected task is displayed as fixed text.
- Prevent editing, completing, or archiving a task selected by an active or pending-review session; the post-timer completion action is the exception after the session ends.
- Saving review leads to Start rest or Skip rest. Rest countdown and start notification begin only on Start rest. Skip rest permits another timer. Ending rest early requires no next-activity text; natural expiry notifies the user and returns to the main screen.
- Keep the session's existing optional focus-area selection and restriction behavior.

## Testing Decisions

- Assert user-visible flows and durable outcomes rather than UI internals or SQL implementation details.
- Extend existing Android timer flow tests to cover task selection, No task, notes, completion, rest choice, and task history.
- Extend controller and repository tests to cover fixed associations, actual elapsed time, totals, rename, archive and restore, old-session migration, and offline persistence.
- Verify rest start and expiry notifications through observable behavior, and verify Skip rest permits a new timer.
- Run applicable checks from `main`. If installing an Android build, launch it and confirm the main screen opens without a crash.

## Out of Scope

- Chrome task interface; due dates, priorities, subtasks, recurrence, automatic task completion, retroactive task assignment, and converting old free-text activity names into tasks.

## Further Notes

- The confirmed interview decisions are recorded in the companion design notes. Preserve the glossary distinction among task, focus area, planned block, and study timer session.
