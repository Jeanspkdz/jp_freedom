# Android tasks and study timer sessions

## Design status

Design interview complete. The implementation spec is [GitHub issue #48](https://github.com/Jeanspkdz/jp_freedom/issues/48) and is mirrored in `docs/specs/android-tasks-implementation.md`.

## Confirmed behavior

- A task is concrete work that can span multiple study timer sessions. A focus area is the broader subject or project.
- This feature targets Android; no Chrome task management or selection UI is requested.
- Users can create tasks beforehand or quickly create one in the timer's task picker.
- Task selection is optional. Each new timer defaults to No task and can be associated with one task.
- Timer setup shows No task by default. Tapping the Task field opens a picker of open tasks with a Create task option.
- Sessions without a task still count toward total study time.
- Tasks have Open and Completed states. Completion is always an explicit user action.
- Ending a session adds its recorded study time to its selected task without automatically completing that task.
- For a linked task, the session review shows that task and offers an optional Mark task complete action. Leaving it unchecked keeps the task open.
- The post-timer screen remains so the user can add additional notes. Remove its Finished/Not finished choice; task completion is a separate, explicit action.
- Notes on the post-timer screen are optional; the user can save it empty. For a linked task, the screen offers an optional Mark task complete action.
- After saving the post-timer screen, offer Start rest and Skip rest. The rest countdown starts only when the user chooses Start rest.
- Skip rest returns to the Android main screen and permits starting another timer immediately.
- Starting a rest immediately shows an Android notification with the remaining rest time.
- The user can end a rest early without entering what they will work on next.
- When rest reaches zero, notify the user and return to the main screen, where another timer can be started.
- The task association, including No task, is fixed when the timer starts and cannot be changed in review. Working on another task requires finishing the current timer and starting a new one with that task selected.
- Show open tasks first and completed tasks in a separate section, with accumulated study time beside each task. Support creating, renaming, completing, and reopening tasks.
- A Tasks screen is accessible from the Android main screen, including when no timer is active.
- Task details show the description, total recorded time, and linked sessions with each session's date, duration, and notes.
- Creating a task requires a title and allows an optional description.
- The timer picker shows open tasks by default. A completed task must be reopened before it can be selected for a new timer.
- Archive unwanted tasks rather than deleting their history. Archived tasks are hidden from selection and can be restored.
- Archived tasks stay hidden from the timer picker regardless of whether they were open or completed when archived.
- Sessions ended early contribute their actual recorded study time to the selected task.
- A task's accumulated time includes every session linked to it, including sessions recorded before it was completed or archived.
- Sessions without a task retain the post-timer screen but require neither a task name nor a Finished/Not finished answer. An activity note is optional.
- Sessions without a task appear in daily history with their recorded duration and any note.
- Tasks are independent of focus areas. Sessions retain their existing optional focus-area selection.
- Renaming a task updates the name shown for all sessions linked to that task, while preserving their recorded time.
- The task list starts empty; existing session activity names and recorded time remain as they are.
- Tasks can be created and used offline on Android.
- Renaming, completing, or archiving the selected task is disabled while its timer and review are in progress; the review may mark it complete.

## Implementation constraints

- Preserve existing session history and recorded durations when adding task associations.
- Keep task creation and use available offline on Android.
