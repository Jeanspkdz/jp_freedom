package com.jp.freedom.tasks.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.tasks.domain.Task
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    initial: Task? = null,
    focusAreas: List<FocusArea>,
    initialFocusAreaId: String? = initial?.focusAreaId,
    onDismiss: () -> Unit,
    onSave: suspend (Task) -> String?,
) {
    var title by rememberSaveable(initial?.id) {mutableStateOf(initial?.title.orEmpty())}
    var description by rememberSaveable(initial?.id) {mutableStateOf(initial?.description.orEmpty())}
    var focusAreaId by rememberSaveable(initial?.id) { mutableStateOf(initialFocusAreaId) }
    var choosingArea by remember { mutableStateOf(false) }
    val selectedArea = focusAreas.firstOrNull { it.id == focusAreaId }
    var saving by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    val scope=rememberCoroutineScope()
    val state=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={!saving})
    ModalBottomSheet(onDismissRequest={if(!saving) onDismiss()},sheetState=state,shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp),
        containerColor=Color(0xFF101526),contentColor=TaskIvory,scrimColor=TaskNight.copy(alpha=.68f),dragHandle={
            Box(Modifier.padding(top=12.dp,bottom=5.dp).size(32.dp,3.dp).background(TaskLavender.copy(alpha=.25f),RoundedCornerShape(2.dp)))
        }) {
        Column(Modifier.fillMaxWidth().heightIn(max=650.dp).background(Brush.linearGradient(listOf(Color(0xFF22223B),Color(0xFF101526)))).imePadding().padding(horizontal=19.dp).padding(top=18.dp,bottom=16.dp)) {
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(bottom=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Text(if(initial==null) "A NEW INTENTION" else "REFINE YOUR INTENTION",color=TaskLavender,fontSize=10.sp,letterSpacing=2.sp)
                Text(if(initial==null) "Create task" else "Rename task",color=TaskIvory,fontSize=28.sp,fontWeight=FontWeight(550))
                Text("Give your next step a little direction.",color=TaskSecondary,fontSize=13.sp)
                val inputColors=OutlinedTextFieldDefaults.colors(focusedTextColor=TaskIvory,unfocusedTextColor=TaskIvory,
                    focusedContainerColor=TaskNight.copy(alpha=.53f),unfocusedContainerColor=TaskNight.copy(alpha=.53f),
                    focusedBorderColor=TaskGold,unfocusedBorderColor=TaskLavender.copy(alpha=.23f),focusedLabelColor=TaskGold,unfocusedLabelColor=TaskMuted,cursorColor=TaskGold)
                OutlinedTextField(title,{title=it;error=null},Modifier.fillMaxWidth(),label={Text(if(initial==null) "Title" else "New title")},singleLine=true,enabled=!saving,shape=RoundedCornerShape(12.dp),colors=inputColors)
                OutlinedTextField(description,{description=it;error=null},Modifier.fillMaxWidth(),label={Text("Description (optional)")},minLines=2,maxLines=5,enabled=!saving,shape=RoundedCornerShape(12.dp),colors=inputColors)
                ExposedDropdownMenuBox(expanded=choosingArea, onExpandedChange={if(!saving) choosingArea=it}) {
                    OutlinedTextField(
                        value=selectedArea?.name.orEmpty(), onValueChange={}, readOnly=true,
                        label={Text("Focus area")},
                        trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(choosingArea)},
                        supportingText={if(selectedArea==null) Text(if(focusAreas.isEmpty()) "Add a focus area in Settings before creating a task." else "Choose a focus area for this task.")},
                        modifier=Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled=!saving),
                        enabled=!saving, shape=RoundedCornerShape(12.dp), colors=inputColors,
                    )
                    ExposedDropdownMenu(expanded=choosingArea,onDismissRequest={choosingArea=false}) {
                        focusAreas.forEach { area -> DropdownMenuItem(text={Text(area.name)},onClick={focusAreaId=area.id;choosingArea=false;error=null}) }
                    }
                }
                error?.let {Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp)}
            }
            CreateTaskButton(label=if(saving) "Saving…" else if(initial==null) "Create task" else "Save",enabled=title.isNotBlank()&&selectedArea!=null&&!saving,shimmer=false,tag="task-editor-submit") {
                if(!saving) scope.launch {
                    saving=true
                    try {
                        error=onSave((initial ?: Task(title=title.trim())).copy(title=title.trim(),description=description.trim(),focusAreaId=selectedArea?.id))
                        if(error==null) onDismiss()
                    } finally {saving=false}
                }
            }
            OutlinedButton(onClick=onDismiss,enabled=!saving,modifier=Modifier.fillMaxWidth().padding(top=9.dp).heightIn(min=48.dp),shape=RoundedCornerShape(13.dp),border=BorderStroke(.7.dp,TaskLavender.copy(alpha=.20f)),colors=ButtonDefaults.outlinedButtonColors(contentColor=TaskLavender)) {Text("Cancel")}
        }
    }
}
