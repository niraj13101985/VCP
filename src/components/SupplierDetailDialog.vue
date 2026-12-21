<template>
  <v-dialog :model-value="dialog" fullscreen scrollable persistent :z-index="2500" @update:model-value="$emit('close')">
    <v-card rounded="lg">
      <v-toolbar color="secondary" density="compact" flat>
        <v-icon class="ml-3" color="white">mdi-inbox-arrow-down</v-icon>
        <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Supplier Package — {{ pkg?.Name || '' }}</v-toolbar-title>
        <v-spacer />
        <v-btn icon color="white" size="small" @click="$emit('close')"><v-icon>mdi-close</v-icon></v-btn>
      </v-toolbar>

      <v-card-text class="pa-0" style="height:65vh;overflow-y:auto">

          <!-- ══════════ SECTION 1: Properties ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4 mt-4">
            <div class="section-frame-header" style="background:#005685"><v-icon size="16" color="white" class="mr-2">mdi-text-box-outline</v-icon>Properties</div>
            <div class="tab-content">
              <template v-if="!editMode">
                <div class="d-flex align-center mb-4">
                  <v-spacer />
                  <v-chip v-if="form.importStatus === 'Ready For Import'" size="x-small" color="grey" variant="tonal" label class="mr-2"><v-icon start size="12">mdi-lock</v-icon>Locked: approved, ready for import</v-chip>
                  <v-btn v-if="can('supplier.compare')" size="small" variant="outlined" color="secondary" rounded="lg" class="mr-2" title="Compare this package with another SDDP or revision" @click="emit('compare', props.pkg?.Id || props.pkg?.id)"><v-icon start size="16">mdi-compare-horizontal</v-icon>Compare</v-btn>
                  <v-btn v-if="canMoveBack" size="small" variant="outlined" color="warning" rounded="lg" class="mr-2" @click="showMoveBack = true"><v-icon start size="16">mdi-undo-variant</v-icon>Move back to In Review</v-btn>
                  <v-btn v-if="canEdit" size="small" variant="outlined" color="primary" rounded="lg" @click="editMode = true"><v-icon start size="16">mdi-pencil</v-icon>Edit</v-btn>
                </div>
                <div class="props-grid">
                  <div class="prop-item"><div class="prop-label">Name</div><div class="prop-value font-weight-bold">{{ form.name }}</div></div>
                  <div class="prop-item"><div class="prop-label">Title</div><div class="prop-value">{{ form.title }}</div></div>
                  <div class="prop-item"><div class="prop-label">Owner</div><div class="prop-value">{{ form.owner }}</div></div>
                  <div class="prop-item"><div class="prop-label">Revision</div><div class="prop-value">{{ form.revision }}</div></div>
                  <div class="prop-item"><div class="prop-label">Sender</div><div class="prop-value">{{ form.sender || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">To Review User Group</div><div class="prop-value">{{ form.reviewType || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Import Status</div><div class="prop-value"><v-chip size="x-small" :color="statusColor(form.importStatus)" variant="flat" label>{{ form.importStatus }}</v-chip></div></div>
                  <div class="prop-item"><div class="prop-label">Consuming App</div><div class="prop-value">{{ Array.isArray(form.consumingApp) ? form.consumingApp.join(', ') : form.consumingApp || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Package File</div><div class="prop-value" style="word-break:break-all">{{ form.packageFileName || '-' }}</div></div>
                  <div class="prop-item">
                    <div class="prop-label">Package Source</div>
                    <div class="prop-value">
                      <span v-if="form.sourceType">{{ SOURCE_LABELS[form.sourceType] || form.sourceType }}</span>
                      <v-chip v-else size="x-small" color="warning" variant="flat" label class="cursor-pointer" @click="openSourceWarning"><v-icon start size="12">mdi-alert</v-icon>Not set</v-chip>
                    </div>
                  </div>
                  <div class="prop-item">
                    <div class="prop-label">Import Mode</div>
                    <div class="prop-value">
                      <span v-if="form.contentMode">{{ MODE_LABELS[form.contentMode] || form.contentMode }}</span>
                      <v-chip v-else size="x-small" color="warning" variant="flat" label class="cursor-pointer" @click="openSourceWarning"><v-icon start size="12">mdi-alert</v-icon>Not set</v-chip>
                    </div>
                  </div>
                  <div v-if="form.contentMode === 'Automatic'" class="prop-item prop-full">
                    <div class="prop-label">PLM Sources (used by Auto Import)</div>
                    <div class="prop-value">
                      <template v-if="savedSources.length">
                        <v-chip v-for="(s, i) in savedSources" :key="i" size="small" variant="tonal" color="primary" label class="mr-2 mb-1">
                          <v-icon start size="14">{{ s.platform === 'MBSE' ? 'mdi-graph-outline' : 'mdi-cloud-outline' }}</v-icon>
                          {{ platformName(s.platform) }} · {{ s.server }}
                          <v-icon v-if="envStatus(s.server) === 'Inactive'" end size="14" color="error" title="This environment is inactive">mdi-alert-circle</v-icon>
                        </v-chip>
                      </template>
                      <v-chip v-else size="x-small" color="warning" variant="flat" label class="cursor-pointer" @click="openSourceWarning"><v-icon start size="12">mdi-alert</v-icon>Not set</v-chip>
                    </div>
                  </div>
                  <div class="prop-item">
                    <div class="prop-label">Source Settings</div>
                    <div class="prop-value">
                      <v-chip v-if="!canEditSource" size="x-small" color="grey" variant="tonal" label><v-icon start size="12">mdi-lock</v-icon>Locked since review started</v-chip>
                      <v-chip v-else size="x-small" color="success" variant="tonal" label><v-icon start size="12">mdi-lock-open-variant</v-icon>Editable</v-chip>
                    </div>
                  </div>
                  <div class="prop-item prop-full"><div class="prop-label">Source Files</div><div class="prop-value" style="word-break:break-all">{{ form.sourceFiles || '-' }}</div></div>
                  <div class="prop-item prop-full"><div class="prop-label">Manifest Files</div><div class="prop-value" style="word-break:break-all">{{ form.manifestFiles || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Created</div><div class="prop-value">{{ form.createdDate }}</div></div>
                  <div class="prop-item"><div class="prop-label">Modified</div><div class="prop-value">{{ form.modifiedDate }}</div></div>
                  <div class="prop-item prop-full">
                    <div class="prop-label">{{ commentLabel }}</div>
                    <div class="prop-value">{{ form.rejectionComment || '-' }}</div>
                  </div>
                </div>
              </template>
              <template v-else>
                <div class="d-flex align-center mb-4"><div class="section-title mb-0"><v-icon size="18" color="primary" class="mr-2">mdi-pencil</v-icon>Edit</div></div>
                <v-form ref="propsForm">
                  <v-row dense>
                    <v-col cols="4"><v-text-field v-model="form.name" label="Name" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.title" label="Title *" density="compact" variant="outlined" :rules="[v => !!v || 'Required']" /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.owner" label="Owner" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.revision" label="Revision" density="compact" variant="outlined" /></v-col>
                    <v-col cols="4"><v-select v-model="form.sender" label="Sender" :items="formOptions.supplierOrg" density="compact" variant="outlined" /></v-col>
                    <v-col cols="4"><v-select v-model="form.reviewType" :items="reviewTypeItems" label="To Review User Group" density="compact" variant="outlined" clearable no-data-text="No active Approval groups in this program" /></v-col>
                    <v-col cols="4"><v-select v-model="form.importStatus" label="Import Status" :items="['Pending','In Review','Imported','Rejected','Failed']" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="6"><v-select v-model="form.consumingApp" label="Consuming App" :items="formOptions.consumingApp" density="compact" variant="outlined" multiple chips /></v-col>
                    <v-col cols="6"><v-text-field v-model="form.packageFileName" label="Package File" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="6" />
                    <!-- Package Source and Import Mode: label and radio buttons on one line, side by side -->
                    <v-col cols="12" md="6">
                      <div class="inline-choice">
                        <span class="inline-choice-label">Package Source *
                          <v-icon v-if="!canEditSource" size="14" color="grey" class="ml-1" title="Locked: the review has started">mdi-lock</v-icon>
                        </span>
                        <v-radio-group v-model="form.sourceType" inline density="compact" hide-details :disabled="!canEditSource"
                                       :rules="[v => !!v || 'Choose Single or Multi Source']">
                          <v-radio label="Single Source" value="Single" />
                          <v-radio label="Multi Source" value="Multi" />
                        </v-radio-group>
                      </div>
                    </v-col>
                    <v-col cols="12" md="6">
                      <div class="inline-choice">
                        <span class="inline-choice-label">Import Mode *
                          <v-icon v-if="!canEditSource" size="14" color="grey" class="ml-1" title="Locked: the review has started">mdi-lock</v-icon>
                        </span>
                        <v-radio-group v-model="form.contentMode" inline density="compact" hide-details :disabled="!canEditSource"
                                       :rules="[v => !!v || 'Choose Automatic or Manual']">
                          <v-radio label="Automatic" value="Automatic" />
                          <v-radio label="Manual" value="Manual" />
                        </v-radio-group>
                      </div>
                    </v-col>
                    <!-- PLM sources (Automatic only): one row for Single, several for Multi. Saved for auto import. -->
                    <template v-if="form.contentMode === 'Automatic'">
                      <v-col v-for="(src, i) in visibleSources" :key="i" cols="12" class="py-0">
                        <v-row dense align="center">
                          <v-col cols="5">
                            <v-select v-model="src.platform" :items="plmPlatforms" item-title="name" item-value="key" label="PLM Platform *"
                                      density="compact" variant="outlined" prepend-inner-icon="mdi-cloud-outline" :disabled="!canEditSource"
                                      :rules="[v => !!v || 'Select a platform']" @update:model-value="src.server = serversFor(src.platform)[0] || ''" />
                          </v-col>
                          <v-col cols="6">
                            <v-select v-model="src.server" :items="serversFor(src.platform)" label="PLM Server Environment *"
                                      density="compact" variant="outlined" prepend-inner-icon="mdi-server" :disabled="!canEditSource"
                                      no-data-text="No servers configured for this platform" :rules="[v => !!v || 'Select a server']" />
                          </v-col>
                          <v-col cols="1" class="d-flex justify-center">
                            <v-btn v-if="canEditSource && form.sourceType === 'Multi' && editSources.length > 1" icon="mdi-close" size="small" variant="text" title="Remove this source" @click="removeEditSource(i)" />
                          </v-col>
                        </v-row>
                      </v-col>
                      <v-col v-if="canEditSource && form.sourceType === 'Multi'" cols="12" class="pt-0 pb-2">
                        <v-btn size="small" variant="tonal" prepend-icon="mdi-plus" @click="addEditSource">Add another PLM source</v-btn>
                      </v-col>
                    </template>
                    <v-col v-if="!canEditSource" cols="12">
                      <div class="text-caption text-grey"><v-icon size="14" class="mr-1">mdi-information-outline</v-icon>Package Source, Import Mode and PLM sources are locked after the package moves to In Review. Only an Admin or System Admin can change them.</div>
                    </v-col>
                    <template v-if="form.importStatus === 'In Review'">
                      <v-col cols="12">
                        <v-divider class="mb-3" />
                        <div class="text-subtitle-2 font-weight-bold mb-2"><v-icon size="18" color="primary" class="mr-1">mdi-clipboard-check</v-icon>Review Decision</div>
                        <v-radio-group v-model="reviewDecision" inline density="compact">
                          <v-radio label="Approve" value="Ready For Import" color="success" />
                          <v-radio label="Reject" value="Rejected" color="error" />
                          <v-radio label="Cancel" value="Failed" color="warning" />
                        </v-radio-group>
                      </v-col>
                      <v-col v-if="reviewDecision" cols="12">
                        <v-textarea v-model="reviewComments" :label="reviewDecision === 'Ready For Import' ? 'Approval comments *' : reviewDecision === 'Rejected' ? 'Rejection reason *' : 'Cancellation reason *'" density="compact" variant="outlined" rows="2" :rules="[v => !!v?.trim() || 'Comments are required']" />
                      </v-col>
                    </template>
                    <v-col v-if="form.importStatus !== 'In Review'" cols="12">
                      <!-- Import Mode shown on top of the comments box -->
                      <div class="comment-mode mb-1">
                        <span class="comment-mode-label">Import Mode:</span>
                        <v-chip v-if="form.contentMode" size="x-small" :color="form.contentMode === 'Automatic' ? 'primary' : 'teal'" variant="flat" label>
                          <v-icon start size="12">{{ form.contentMode === 'Automatic' ? 'mdi-auto-fix' : 'mdi-hand-back-right-outline' }}</v-icon>{{ form.contentMode }}
                        </v-chip>
                        <v-chip v-else size="x-small" color="warning" variant="flat" label>Not set</v-chip>
                      </div>
                      <v-textarea v-model="form.rejectionComment" label="Comments" density="compact" variant="outlined" rows="2" hide-details="auto" />
                    </v-col>
                  </v-row>
                </v-form>
                <v-alert v-if="saveError" type="error" variant="tonal" density="compact" class="mt-3" closable @click:close="saveError = ''">{{ saveError }}</v-alert>
                <div class="d-flex justify-end ga-2 mt-3">
                  <v-btn variant="outlined" rounded="lg" @click="cancelEdit">Cancel</v-btn>
                  <v-btn color="primary" variant="flat" rounded="lg" :loading="saving" @click="saveProps"><v-icon start>mdi-content-save</v-icon>Save</v-btn>
                </div>
              </template>
            </div>
          </v-card>

          <!-- ══════════ SECTION 2: Workflow ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#3949ab" role="button" tabindex="0" :aria-expanded="openFrames.workflow ? 'true' : 'false'" @click="toggleFrame('workflow')" @keydown.enter.prevent="toggleFrame('workflow')" @keydown.space.prevent="toggleFrame('workflow')"><v-icon size="16" color="white" class="mr-2">mdi-state-machine</v-icon>Workflow<v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ form.importStatus }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.workflow ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.workflow" class="tab-content">
              <SddpWorkflowDiagram :status="form.importStatus" :history="history" :comment="form.rejectionComment" />
              <div v-if="form.importStatus === 'In Review' && canEdit" class="wf-hint mt-2">
                <v-icon size="16" color="primary" class="mr-1">mdi-information-outline</v-icon>
                Click <b class="mx-1">Edit</b> in Properties and choose a Review Decision (Approve, Reject or Cancel) with comments to move this package on.
              </div>
              <div v-else-if="form.importStatus === 'Pending'" class="wf-hint mt-2">
                <v-icon size="16" color="primary" class="mr-1">mdi-information-outline</v-icon>
                Download a file in the Files section to start the review. The status then changes to In Review.
              </div>
              <div v-else-if="form.importStatus === 'Ready For Import'" class="wf-hint mt-2">
                <v-icon size="16" color="primary" class="mr-1">mdi-information-outline</v-icon>
                Approved. In the Supplier Inbox choose an import action: Manual Import (3DXML or MDZIP / other) sets Imported; 3DXML Auto Import sets Imported when it succeeds and Failed when it fails.
              </div>
              <div v-else-if="['Rejected', 'Failed'].includes(form.importStatus) && form.rejectionComment" class="wf-hint wf-hint-end mt-2">
                <v-icon size="16" color="error" class="mr-1">mdi-comment-alert-outline</v-icon>
                <b class="mr-1">{{ commentLabel }}:</b>{{ form.rejectionComment }}
              </div>
            </div>
          </v-card>

          <!-- ══════════ SECTION 3: Files ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#0288d1" role="button" tabindex="0" :aria-expanded="openFrames.files ? 'true' : 'false'" @click="toggleFrame('files')" @keydown.enter.prevent="toggleFrame('files')" @keydown.space.prevent="toggleFrame('files')"><v-icon size="16" color="white" class="mr-2">mdi-paperclip</v-icon>Files <v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ files.length }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.files ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.files" class="tab-content">
              <div v-if="!canChangeFiles" class="text-caption text-grey mb-2"><v-icon size="14" class="mr-1">mdi-lock</v-icon>Files can be uploaded or deleted only in Pending or In Review.</div>
              <div v-if="canChangeFiles" class="drop-zone" :class="{'drop-active':isDragging}" @dragenter.prevent="isDragging=true" @dragover.prevent="isDragging=true" @dragleave.prevent="isDragging=false" @drop.prevent="onDrop" @click="fileInputEl?.click()">
                <input ref="fileInputEl" type="file" multiple accept=".zip" hidden @change="onFileSelect" />
                <v-icon size="32" :color="isDragging?'primary':'grey-lighten-1'" class="mb-1">{{ isDragging?'mdi-cloud-upload':'mdi-cloud-upload-outline' }}</v-icon>
                <div class="text-body-2" :class="isDragging?'text-primary font-weight-bold':'text-grey'">{{ isDragging ? 'Drop here' : 'Drag & drop .zip files, or browse' }}</div>
              </div>
              <v-progress-linear v-if="uploading" :model-value="uploadProgress" color="primary" height="4" rounded class="mt-2" />
              <div v-if="files.length > 0" class="file-list mt-3">
                <div v-for="f in files" :key="f.Id" class="file-row">
                  <v-icon size="18" color="amber" class="mr-2">mdi-folder-zip</v-icon>
                  <div class="file-info">
                    <div class="file-name">{{ f.FileName }}</div>
                    <div class="file-meta">{{ fmtSize(f.FileSize) }} · {{ f.FileFormat }} · {{ fmtDate(f.UploadedAt) }}</div>
                  </div>
                  <v-btn icon size="x-small" variant="text" color="primary" class="mr-1" @click="downloadFile(f.Id, f.FileName)"><v-icon size="16">mdi-download</v-icon></v-btn>
                  <v-btn v-if="canChangeFiles" icon size="x-small" variant="text" color="error" @click="removeFile(f.Id)"><v-icon size="16">mdi-delete-outline</v-icon></v-btn>
                </div>
              </div>
              <div v-else-if="!uploading" class="text-grey text-body-2 text-center py-6">No files uploaded.</div>
            </div>
          </v-card>

          <!-- ══════════ SECTION 4: History (last) ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#616161" role="button" tabindex="0" :aria-expanded="openFrames.history ? 'true' : 'false'" @click="toggleFrame('history')" @keydown.enter.prevent="toggleFrame('history')" @keydown.space.prevent="toggleFrame('history')"><v-icon size="16" color="white" class="mr-2">mdi-history</v-icon>History <v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ history.length }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.history ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.history" class="tab-content">
              <div v-if="history.length === 0" class="text-grey text-body-2 text-center py-6">No history yet.</div>
              <div v-else class="history-list">
                <div v-for="h in history" :key="h.Id" class="history-item">
                  <div class="hist-icon" :class="histClass(h.Action)"><v-icon size="14" color="white">{{ histIcon(h.Action) }}</v-icon></div>
                  <div class="hist-body">
                    <div class="hist-text"><strong>{{ h.UserName || 'System' }}</strong> · {{ histLabel(h.Action) }}</div>
                    <div v-if="h.Detail" class="hist-detail">{{ h.Detail }}</div>
                    <div class="hist-meta">{{ fmtDate(h.CreatedAt) }}</div>
                  </div>
                </div>
              </div>
            </div>
          </v-card>

      </v-card-text>
    </v-card>

    <!-- Move back: Ready For Import -> In Review -->
    <v-dialog v-model="showMoveBack" max-width="480" :z-index="2600">
      <v-card rounded="lg">
        <v-card-title class="text-subtitle-1 font-weight-bold">Move back to In Review</v-card-title>
        <v-card-text>
          <div class="text-body-2 mb-3">The package returns to In Review so it can be changed and decided again.</div>
          <v-textarea v-model="moveBackReason" label="Reason *" density="compact" variant="outlined" rows="2" autofocus />
          <v-alert v-if="moveBackError" type="error" variant="tonal" density="compact">{{ moveBackError }}</v-alert>
        </v-card-text>
        <v-card-actions>
          <v-spacer />
          <v-btn variant="outlined" rounded="lg" @click="showMoveBack = false">Cancel</v-btn>
          <v-btn color="warning" variant="flat" rounded="lg" :loading="movingBack" :disabled="!moveBackReason.trim()" @click="moveBackToReview">Move back</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>

    <!-- Warning card: Package Source / Import Mode not set -->
    <v-dialog v-model="sourceWarn" max-width="560" :z-index="2600">
      <v-card rounded="lg">
        <v-toolbar color="warning" density="compact" flat>
          <v-icon class="ml-3" color="white">mdi-alert</v-icon>
          <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Package Source not set</v-toolbar-title>
          <v-spacer />
          <v-btn icon color="white" size="small" @click="sourceWarn = false"><v-icon>mdi-close</v-icon></v-btn>
        </v-toolbar>
        <v-card-text class="pt-4">
          <div class="text-body-2 mb-3">
            <template v-if="form.sourceType && form.contentMode">
              <b>{{ form.name }}</b> is set to <b>Automatic</b> but has no <b>PLM platform and server</b>. Auto Import needs them.
            </template>
            <template v-else>
              <b>{{ form.name }}</b> has no
              <b v-if="!form.sourceType">Package Source</b><template v-if="!form.sourceType && !form.contentMode"> and no </template><b v-if="!form.contentMode">Import Mode</b>.
              Set them as in the Create Package form so the package is processed the right way.
            </template>
          </div>
          <template v-if="canEdit && canEditSource">
            <div class="inline-choice">
              <span class="inline-choice-label" style="min-width:120px">Package Source</span>
              <v-radio-group v-model="sourceDraft.sourceType" inline density="compact" hide-details>
                <v-radio label="Single Source" value="Single" />
                <v-radio label="Multi Source" value="Multi" />
              </v-radio-group>
            </div>
            <div class="inline-choice">
              <span class="inline-choice-label" style="min-width:120px">Import Mode</span>
              <v-radio-group v-model="sourceDraft.contentMode" inline density="compact" hide-details>
                <v-radio label="Automatic" value="Automatic" />
                <v-radio label="Manual" value="Manual" />
              </v-radio-group>
            </div>
            <template v-if="sourceDraft.contentMode === 'Automatic'">
              <div class="text-subtitle-2 font-weight-bold mt-3 mb-2">PLM Source{{ sourceDraft.sourceType === 'Multi' ? 's' : '' }} for Auto Import</div>
              <v-row v-for="(src, i) in visibleDraftSources" :key="i" dense align="center">
                <v-col cols="5">
                  <v-select v-model="src.platform" :items="plmPlatforms" item-title="name" item-value="key" label="PLM Platform"
                            density="compact" variant="outlined" hide-details @update:model-value="src.server = serversFor(src.platform)[0] || ''" />
                </v-col>
                <v-col cols="6">
                  <v-select v-model="src.server" :items="serversFor(src.platform)" label="PLM Server Environment"
                            density="compact" variant="outlined" hide-details no-data-text="No servers configured for this platform" />
                </v-col>
                <v-col cols="1" class="d-flex justify-center">
                  <v-btn v-if="sourceDraft.sourceType === 'Multi' && draftSources.length > 1" icon="mdi-close" size="small" variant="text" @click="removeDraftSource(i)" />
                </v-col>
              </v-row>
              <v-btn v-if="sourceDraft.sourceType === 'Multi'" size="small" variant="tonal" prepend-icon="mdi-plus" class="mt-2" @click="addDraftSource">Add another PLM source</v-btn>
            </template>
          </template>
          <v-alert v-else type="info" variant="tonal" density="compact">
            {{ canEdit ? 'The review has started, so only an Admin or System Admin can set these now.' : 'Ask the package owner, a Leader or an Admin to set them.' }}
          </v-alert>
          <v-alert v-if="sourceError" type="error" variant="tonal" density="compact" class="mt-3">{{ sourceError }}</v-alert>
        </v-card-text>
        <v-card-actions class="px-4 pb-4">
          <v-spacer />
          <v-btn variant="outlined" rounded="lg" @click="sourceWarn = false">Later</v-btn>
          <v-btn v-if="canEdit && canEditSource" variant="flat" color="primary" rounded="lg" :loading="sourceSaving"
                 :disabled="!sourceDraft.sourceType || !sourceDraft.contentMode || (sourceDraft.contentMode === 'Automatic' && !cleanSources(draftSources, sourceDraft.sourceType).length)"
                 @click="saveSourceFromWarning">
            <v-icon start>mdi-content-save</v-icon>Save
          </v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </v-dialog>
</template>

<script setup>
import { ref, reactive, computed, watch } from 'vue'
import axios from 'axios'
import { authApi } from '../composables/useAuthApi.js'
import SddpWorkflowDiagram from './SddpWorkflowDiagram.vue'
import { useRbac } from '../composables/useRbac.js'
import { formOptions, loadFormOptions } from '../composables/useFormOptions.js'

const { can } = useRbac()
loadFormOptions()
const props = defineProps({ dialog: Boolean, pkg: Object })

// Properties is always open. The other frames start collapsed each time the dialog opens; a click on a header opens or closes that frame
const FRAME_KEYS = ['workflow', 'files', 'history']
const openFrames = reactive(Object.fromEntries(FRAME_KEYS.map(k => [k, false])))
function toggleFrame (key) { openFrames[key] = !openFrames[key] }
watch(() => props.dialog, (open) => { if (open) FRAME_KEYS.forEach(k => { openFrames[k] = false }) })
const emit = defineEmits(['close', 'updated', 'compare'])

const activeTab = ref('properties')
const editMode = ref(false)
const saving = ref(false)
const propsForm = ref(null)
const files = ref([])
const history = ref([])
const reviewDecision = ref(null)
const reviewComments = ref('')
const saveError = ref('')

const commentLabel = computed(() => {
  const s = form.importStatus
  if (s === 'Ready For Import' || s === 'Imported') return 'Approval Comments'
  if (s === 'Rejected') return 'Rejection Comments'
  if (s === 'Failed') return 'Cancellation Comments'
  return 'Comments'
})

const canEdit = computed(() => {
  // Ready For Import is locked: properties cannot be edited until an Admin / Leader moves it back to In Review
  if (['Ready For Import', 'Imported', 'Rejected', 'Failed'].includes(form.importStatus)) return false
  const role = localStorage.getItem('userRole') || 'viewer'
  if (role === 'admin' || role === 'sysadmin' || role === 'leader') return true
  const createdBy = props.pkg?.CreatedBy || props.pkg?.createdBy
  let userId = null
  try { userId = JSON.parse(atob(localStorage.getItem('authToken').split('.')[1])).sub } catch {}
  if (createdBy && userId && createdBy === userId) return true
  return false
})
// Ready For Import -> In Review: admin, sysadmin and leader (same roles as the review decision), reason required
const canMoveBack = computed(() => form.importStatus === 'Ready For Import' && ['admin', 'sysadmin', 'leader'].includes(localStorage.getItem('userRole') || ''))
const showMoveBack = ref(false)
const moveBackReason = ref('')
const movingBack = ref(false)
const moveBackError = ref('')
async function moveBackToReview () {
  if (!moveBackReason.value.trim()) return
  movingBack.value = true; moveBackError.value = ''
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/supplier-packages/${props.pkg.Id || props.pkg.id}`, {
      importStatus: 'In Review',
      rejectionComment: `Moved back to In Review: ${moveBackReason.value.trim()}`
    }, { headers: { Authorization: `Bearer ${token}` } })
    showMoveBack.value = false; moveBackReason.value = ''
    emit('updated'); await loadAll()
  } catch (e) {
    moveBackError.value = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { movingBack.value = false }
}
// Upload / delete files only in Pending and In Review
const canChangeFiles = computed(() => ['Pending', 'In Review'].includes(form.importStatus))
const uploading = ref(false)
const uploadProgress = ref(0)
const isDragging = ref(false)
const fileInputEl = ref(null)

// Review Type options: active Approval user groups of the current program (the saved value is always kept in the list)
const reviewTypeOptions = ref([])
const reviewTypeItems = computed(() => {
  const set = new Set(reviewTypeOptions.value)
  if (form.reviewType) set.add(form.reviewType)
  return [...set]
})
async function loadReviewTypes () {
  try {
    const res = await authApi.get('/groups/type/Review')
    reviewTypeOptions.value = (res.data?.data || []).map(g => g.Name)
  } catch { reviewTypeOptions.value = [] }
}

const form = reactive({ name:'',title:'',owner:'',revision:'',sender:'',reviewType:'',importStatus:'',consumingApp:'',packageFileName:'',sourceFiles:'',manifestFiles:'',createdDate:'',modifiedDate:'',rejectionComment:'',sourceType:'',contentMode:'' })

// ── Package Source / Content Mode (same choices as the DDP create form) ──
const SOURCE_LABELS = { Single: 'Single Source', Multi: 'Multi Source' }
const MODE_LABELS = { Automatic: 'Automatic', Manual: 'Manual' }
const userRole = () => localStorage.getItem('userRole') || 'viewer'
const sourceMissing = computed(() => !form.sourceType || !form.contentMode || (form.contentMode === 'Automatic' && !savedSources.value.length))
// Editable while Pending; after the review starts only admin / sysadmin (not leader or creator). Backend enforces the same rule.
const canEditSource = computed(() => form.importStatus === 'Pending' || ['admin', 'sysadmin'].includes(userRole()))
const sourceWarn = ref(false)
const sourceDraft = reactive({ sourceType: '', contentMode: '' })
const sourceSaving = ref(false)
const sourceError = ref('')
function openSourceWarning () {
  sourceDraft.sourceType = form.sourceType || ''
  sourceDraft.contentMode = form.contentMode || ''
  draftSources.value = savedSources.value.length ? savedSources.value.map(s => ({ ...s })) : [defaultSource()]
  sourceError.value = ''
  sourceWarn.value = true
}
async function saveSourceFromWarning () {
  if (!sourceDraft.sourceType || !sourceDraft.contentMode) { sourceError.value = 'Choose both Package Source and Import Mode.'; return }
  const list = sourceDraft.contentMode === 'Automatic' ? cleanSources(draftSources.value, sourceDraft.sourceType) : []
  if (sourceDraft.contentMode === 'Automatic' && !list.length) { sourceError.value = 'Choose a PLM platform and server for Automatic content.'; return }
  sourceSaving.value = true; sourceError.value = ''
  try {
    await authApi.put(`/supplier-packages/${props.pkg.Id || props.pkg.id}`, {
      sourceType: sourceDraft.sourceType, contentMode: sourceDraft.contentMode, sources: JSON.stringify(list)
    })
    form.sourceType = sourceDraft.sourceType
    form.contentMode = sourceDraft.contentMode
    savedSources.value = list
    sourceWarn.value = false
    emit('updated'); await loadAll()
  } catch (e) {
    sourceError.value = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { sourceSaving.value = false }
}

// ── PLM platforms and servers (same lists as the Create Package form) ──
const plmPlatforms = ref([{ key: '3DX', name: '3D Experience - 3DX' }])
const plmServers = ref([])
const mbseServers = ref([])
const programRestricted = ref(false)
const envStatuses = ref({})
function serversFor (platform) {
  if (platform === '3DX') return plmServers.value
  if (platform === 'MBSE') return mbseServers.value
  return []
}
function platformName (key) { return plmPlatforms.value.find(p => p.key === key)?.name || key }
function envStatus (server) { return envStatuses.value[server] || '' }
async function loadPlmConfig () {
  try {
    // X-Program-Id: only the environments configured for the current program are returned
    const res = await axios.get('/config/server-urls', { headers: { 'X-Program-Id': localStorage.getItem('programId') || '' } })
    if (res.data?.platforms) plmPlatforms.value = res.data.platforms
    mbseServers.value = Array.isArray(res.data?.mbseServers) ? res.data.mbseServers : []
    plmServers.value = (res.data?.urls || []).map(u => (typeof u === 'string' ? u : '').split('|')[0] || '').filter(Boolean)
    programRestricted.value = !!res.data?.programRestricted
  } catch { /* lists stay empty */ }
}
const defaultSource = () => ({ platform: '3DX', server: plmServers.value[0] || '' })
// Remove empty rows and duplicates; Single keeps the first row only
function cleanSources (rows, sourceType) {
  const seen = new Set()
  const list = rows.filter(s => s.platform && s.server)
    .filter(s => { const k = s.platform + '|' + s.server; if (seen.has(k)) return false; seen.add(k); return true })
    .map(s => ({ platform: s.platform, server: s.server }))
  return sourceType === 'Single' ? list.slice(0, 1) : list
}

// Saved sources (from SupplierPackages.Sources / linked environments)
const savedSources = ref([])
function parseSourcesJson (json) {
  try { const a = JSON.parse(json || '[]'); return Array.isArray(a) ? a.filter(s => s && s.platform && s.server) : [] } catch { return [] }
}
async function loadLinkedEnvironments () {
  try {
    const res = await authApi.get(`/supplier-packages/${props.pkg.Id || props.pkg.id}/environments`)
    const rows = res.data?.data || []
    envStatuses.value = Object.fromEntries(rows.map(r => [r.ServerName, r.Status]))
    if (!savedSources.value.length && rows.length) savedSources.value = rows.map(r => ({ platform: r.Platform, server: r.ServerName }))
  } catch { /* optional */ }
}

// Edit form rows
const editSources = ref([])
const visibleSources = computed(() => form.sourceType === 'Multi' ? editSources.value : editSources.value.slice(0, 1))
function addEditSource () { editSources.value.push({ platform: '3DX', server: '' }) }
function removeEditSource (i) { editSources.value.splice(i, 1); if (!editSources.value.length) editSources.value = [defaultSource()] }
function resetEditSources () {
  editSources.value = savedSources.value.length ? savedSources.value.map(s => ({ ...s })) : [defaultSource()]
}
watch(() => form.contentMode, (m) => { if (m === 'Automatic' && !editSources.value.length) editSources.value = [defaultSource()] })
watch(editMode, (on) => { if (on) resetEditSources() })

// Warning popup rows
const draftSources = ref([])
const visibleDraftSources = computed(() => sourceDraft.sourceType === 'Multi' ? draftSources.value : draftSources.value.slice(0, 1))
function addDraftSource () { draftSources.value.push({ platform: '3DX', server: '' }) }
function removeDraftSource (i) { draftSources.value.splice(i, 1); if (!draftSources.value.length) draftSources.value = [defaultSource()] }

function populate () {
  const p = props.pkg; if (!p) return
  Object.assign(form, {
    name: p.Name||'', title: p.Title||'', owner: p.OwnerFullName||p.Owner||'', revision: p.Revision||'A',
    sender: p.Sender||'', reviewType: p.ReviewType||'', importStatus: p.ImportStatus||'Pending', consumingApp: (p.ConsumingApp||'').split(',').map(s=>s.trim()).filter(Boolean),
    packageFileName: p.PackageFileName||'', sourceFiles: p.SourceFiles||'', manifestFiles: p.ManifestFiles||'', createdDate: fmtDate(p.CreatedAt), modifiedDate: fmtDate(p.UpdatedAt),
    rejectionComment: p.RejectionComment||'',
    sourceType: p.SourceType||'', contentMode: p.ContentMode||''
  })
  savedSources.value = parseSourcesJson(p.Sources)
}

watch(() => props.dialog, async (open) => {
  if (open && props.pkg) {
    activeTab.value='properties'; editMode.value=false; reviewDecision.value=null; reviewComments.value=''; sourceWarn.value=false
    populate(); loadReviewTypes()
    await loadPlmConfig()
    await loadLinkedEnvironments()
    // Not set yet: warn when the properties open (editors can set it right in the popup)
    if (sourceMissing.value) openSourceWarning()
    await loadAll()
  }
})

// Re-read the package from the DB so status, comments and properties match the server
// (the workflow diagram and the review buttons follow form.importStatus).
async function refreshPackage () {
  const id = props.pkg?.Id || props.pkg?.id; if (!id) return
  try {
    const res = await authApi.get(`/supplier-packages/${id}`)
    const raw = res.data?.data; if (!raw) return
    // Accept PascalCase (as the list returns it) or camelCase keys
    const p = new Proxy(raw, { get: (t, k) => t[k] ?? (typeof k === 'string' ? t[k.charAt(0).toLowerCase() + k.slice(1)] : undefined) })
    Object.assign(form, {
      title: p.Title ?? form.title, owner: p.OwnerFullName || p.Owner || form.owner, revision: p.Revision || form.revision,
      sender: p.Sender ?? form.sender, reviewType: p.ReviewType ?? form.reviewType,
      importStatus: p.ImportStatus || form.importStatus,
      consumingApp: (p.ConsumingApp || '').split(',').map(s => s.trim()).filter(Boolean),
      packageFileName: p.PackageFileName ?? form.packageFileName, sourceFiles: p.SourceFiles ?? form.sourceFiles,
      manifestFiles: p.ManifestFiles ?? form.manifestFiles, modifiedDate: fmtDate(p.UpdatedAt),
      rejectionComment: p.RejectionComment ?? ''
    })
    if (p.SourceType !== undefined) form.sourceType = p.SourceType || ''
    if (p.ContentMode !== undefined) form.contentMode = p.ContentMode || ''
    if (p.Sources !== undefined) savedSources.value = parseSourcesJson(p.Sources)
  } catch { /* keep current values */ }
}

async function loadAll () {
  const id = props.pkg?.Id || props.pkg?.id; if (!id) return
  await refreshPackage()
  try {
    const [fRes, hRes] = await Promise.allSettled([
      authApi.get(`/supplier-packages/${id}/files`),
      authApi.get(`/supplier-packages/${id}/history`)
    ])
    files.value = fRes.status === 'fulfilled' ? (fRes.value.data?.data || []) : []
    history.value = hRes.status === 'fulfilled' ? (hRes.value.data?.data || []) : []
  } catch { /* ignore */ }
}

async function saveProps () {
  const { valid } = await propsForm.value.validate(); if (!valid) return

  // Validate review comments if decision was made
  if (form.importStatus === 'In Review' && reviewDecision.value && !reviewComments.value?.trim()) return

  saving.value = true
  saveError.value = ''
  try {
    const token = localStorage.getItem('authToken')
    const payload = { title:form.title, revision:form.revision, sender:form.sender, reviewType:form.reviewType || undefined, consumingApp: Array.isArray(form.consumingApp) ? form.consumingApp.join(',') : form.consumingApp }
    let sentSources = null
    if (canEditSource.value) {
      payload.sourceType = form.sourceType || undefined
      payload.contentMode = form.contentMode || undefined
      if (form.contentMode === 'Automatic') {
        sentSources = cleanSources(editSources.value, form.sourceType)
        if (!sentSources.length) { saveError.value = 'Choose a PLM platform and server for Automatic content.'; saving.value = false; return }
      } else if (form.contentMode === 'Manual') {
        sentSources = []
      }
      if (sentSources) payload.sources = JSON.stringify(sentSources)
    }

    if (form.importStatus === 'In Review' && reviewDecision.value) {
      payload.importStatus = reviewDecision.value
      payload.rejectionComment = reviewComments.value
    } else {
      payload.rejectionComment = form.rejectionComment
    }

    await authApi.put(`/supplier-packages/${props.pkg.Id||props.pkg.id}`, payload, { headers:{ Authorization:`Bearer ${token}` } })

    if (reviewDecision.value) {
      form.importStatus = reviewDecision.value
      form.rejectionComment = reviewComments.value
    }
    if (sentSources) savedSources.value = sentSources

    editMode.value = false; reviewDecision.value = null; reviewComments.value = ''
    emit('updated'); await loadAll()
  } catch (e) {
    saveError.value = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { saving.value = false }
}

function cancelEdit () { populate(); editMode.value = false; reviewDecision.value = null; reviewComments.value = ''; saveError.value = '' }

// File upload
function onDrop (e) { isDragging.value=false; const f=e.dataTransfer?.files; if(f?.length) uploadFiles(f) }
function onFileSelect (e) { const f=e.target?.files; if(f?.length) uploadFiles(f); e.target.value='' }

async function uploadFiles (fileList) {
  const id = props.pkg?.Id||props.pkg?.id; if (!id) return
  uploading.value=true; uploadProgress.value=0
  try {
    const token = localStorage.getItem('authToken')
    const fd = new FormData()
    for (let i=0;i<fileList.length;i++) fd.append('files', fileList[i])
    const { AUTH_BASE } = await import('../composables/useAuthApi.js')
    const axios = (await import('axios')).default
    await axios.post(`${AUTH_BASE}/supplier-packages/${id}/upload`, fd, {
      headers:{ Authorization:`Bearer ${token}`, 'Content-Type':'multipart/form-data' },
      timeout:0,
      onUploadProgress (e) { if(e.total) uploadProgress.value=Math.round((e.loaded/e.total)*100) }
    })
    await loadAll()
  } catch (e) { console.error('Upload failed:', e.message) }
  finally { uploading.value=false; uploadProgress.value=0 }
}

async function removeFile (fileId) {
  try {
    const token = localStorage.getItem('authToken')
    await authApi.delete(`/supplier-packages/files/${fileId}`, { headers:{ Authorization:`Bearer ${token}` } })
    await loadAll()
  } catch (e) { console.error(e.message) }
}

async function downloadFile (fileId, fileName) {
  // Step 1: Mark as reviewed (update status in DB)
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.post(`/supplier-packages/mark-reviewed/${fileId}`, {}, {
      headers: { Authorization: `Bearer ${token}` }
    })
    if (res.data?.statusChanged) {
      form.importStatus = 'In Review'
    }
  } catch (e) {
    console.error('Mark reviewed failed:', e.message)
  }

  // Step 2: Trigger browser download via axios (with auth)
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get(`/supplier-packages/download/${fileId}`, {
      responseType: 'blob',
      headers: { Authorization: `Bearer ${token}` }
    })
    const url = window.URL.createObjectURL(new Blob([res.data]))
    const a = document.createElement('a')
    a.href = url; a.download = fileName; a.style.display = 'none'
    document.body.appendChild(a); a.click(); document.body.removeChild(a)
    window.URL.revokeObjectURL(url)
  } catch (e) {
    console.error('Download failed:', e.message)
  }

  // Step 3: Reload data
  emit('updated')
  await loadAll()
}

function fmtDate (d) { if(!d) return '-'; try { return new Date(d).toLocaleString('en-US',{month:'short',day:'numeric',year:'numeric',hour:'numeric',minute:'2-digit',hour12:true}) } catch { return d } }
function fmtSize (b) { if(!b) return '-'; if(b<1024) return b+' B'; if(b<1048576) return (b/1024).toFixed(1)+' KB'; return (b/1048576).toFixed(1)+' MB' }
function statusColor (s) { return {Pending:'warning','Ready For Import':'teal',Imported:'success','In Review':'info',Rejected:'error',Failed:'error'}[s]||'grey' }
function histIcon (a) { return {CREATED:'mdi-plus-circle',UPDATED:'mdi-pencil-circle',FILES_UPLOADED:'mdi-cloud-upload',FILE_REMOVED:'mdi-delete-circle',FILE_DOWNLOADED:'mdi-download-circle',STATUS_APPROVED:'mdi-check-decagram',STATUS_REJECTED:'mdi-close-octagon',STATUS_CANCELLED:'mdi-cancel'}[(a||'').toUpperCase()]||'mdi-circle' }
function histClass (a) { return {CREATED:'hist-create',UPDATED:'hist-update',FILES_UPLOADED:'hist-upload',FILE_REMOVED:'hist-delete',FILE_DOWNLOADED:'hist-download',STATUS_APPROVED:'hist-approved',STATUS_REJECTED:'hist-rejected',STATUS_CANCELLED:'hist-cancelled'}[(a||'').toUpperCase()]||'hist-default' }
function histLabel (a) { return {CREATED:'Created package',UPDATED:'Updated properties',FILES_UPLOADED:'Uploaded files',FILE_REMOVED:'Removed a file',FILE_DOWNLOADED:'Downloaded file',STATUS_APPROVED:'Approved / Imported',STATUS_REJECTED:'Rejected',STATUS_CANCELLED:'Cancelled'}[(a||'').toUpperCase()]||a }
</script>

<style scoped>
.tab-content { padding:16px 20px; }
.section-title { font-size:14px; font-weight:700; color:#1a1a2e; display:flex; align-items:center; margin-bottom:12px; }
.section-frame { overflow:hidden; border:1px solid #e0e4e8; }
.section-frame-header { padding:8px 16px; color:white; font-size:13px; font-weight:600; display:flex; align-items:center; letter-spacing:0.3px; }
.frame-toggle { cursor: pointer; user-select: none; } .frame-toggle:hover { filter: brightness(1.08); } .frame-toggle:focus-visible { outline: 2px solid #ffffff; outline-offset: -4px; }
.props-grid { display:grid; grid-template-columns:repeat(3,1fr); gap:16px; }
.prop-item { } .prop-full { grid-column:1/-1; }
.prop-label { font-size:11px; font-weight:600; text-transform:uppercase; letter-spacing:.5px; color:#999; margin-bottom:4px; }
.prop-value { font-size:13px; color:#333; min-height:20px; }

.drop-zone { border:2px dashed #d0d0d0; border-radius:12px; padding:20px; text-align:center; cursor:pointer; transition:all .2s; background:#fafbfc; }
.drop-zone:hover { border-color:#005685; background:#f0f6fb; }
.drop-active { border-color:#005685; background:#e3f0fa; border-style:solid; }

.file-list { display:flex; flex-direction:column; gap:6px; }
.file-row { display:flex; align-items:center; padding:8px 12px; background:#fafbfc; border-radius:8px; border:1px solid #f0f0f0; }
.file-row:hover { background:#f0f6fb; }
.file-info { flex:1; min-width:0; }
.file-name { font-size:13px; font-weight:600; color:#1a1a2e; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.file-meta { font-size:11px; color:#999; }

.wf-hint { display:flex; align-items:center; flex-wrap:wrap; font-size:12px; color:#33415c; background:#eef4fb; border:1px solid #d6e4f2; border-radius:8px; padding:8px 12px; }
.wf-hint-end { background:#fdecea; border-color:#f5c6c2; color:#7f1d1d; }

.inline-choice { display:flex; align-items:center; flex-wrap:wrap; gap:4px 12px; min-height:40px; }
.inline-choice-label { font-size:14px; font-weight:700; color:#1a1a2e; white-space:nowrap; display:inline-flex; align-items:center; }
.inline-choice :deep(.v-radio-group), .inline-choice :deep(.v-input) { flex:0 1 auto; }
.comment-mode { display:flex; align-items:center; gap:8px; font-size:12px; }
.comment-mode-label { font-weight:700; color:#5f6b7a; text-transform:uppercase; letter-spacing:.4px; font-size:11px; }

.history-list { display:flex; flex-direction:column; gap:10px; }
.history-item { display:flex; gap:12px; align-items:flex-start; }
.hist-icon { width:28px; height:28px; border-radius:50%; display:flex; align-items:center; justify-content:center; flex-shrink:0; }
.hist-create { background:#005685; } .hist-update { background:#9C27B0; } .hist-upload { background:#0288d1; } .hist-delete { background:#f44336; } .hist-download { background:#4CAF50; } .hist-approved { background:#4CAF50; } .hist-rejected { background:#d32f2f; } .hist-cancelled { background:#ff9800; } .hist-default { background:#999; }
.hist-body { flex:1; } .hist-text { font-size:13px; color:#333; } .hist-detail { font-size:12px; color:#666; margin-top:2px; } .hist-meta { font-size:11px; color:#999; margin-top:2px; }
</style>
