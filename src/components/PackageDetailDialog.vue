<template>
  <v-dialog :model-value="dialog" fullscreen class="property-dialog" scrollable persistent :z-index="2500" @update:model-value="$emit('close')">
    <v-card rounded="lg" class="pkg-detail-card">

      <!-- Header -->
      <v-toolbar color="secondary" density="compact" flat>
        <v-icon class="ml-3" color="white">mdi-package-variant</v-icon>
        <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">
          Package Details — {{ pkg?.name || '' }}
        </v-toolbar-title>
        <v-spacer />
        <v-btn icon color="white" size="small" @click="$emit('close')">
          <v-icon>mdi-close</v-icon>
        </v-btn>
      </v-toolbar>

      <!-- Tabs removed — single scrollable page -->
      <v-card-text class="pa-0" style="height: 70vh; overflow-y: auto">

          <!-- ══════════ SECTION 1: Properties ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4 mt-4">
            <div class="section-frame-header" style="background:#005685"><v-icon size="16" color="white" class="mr-2">mdi-text-box-outline</v-icon>Package Properties</div>
            <div class="tab-content">

              <!-- View Mode -->
              <template v-if="!editMode">
                <div class="d-flex align-center mb-4">
                  <div class="section-title mb-0">Package Properties</div>
                  <v-spacer />
                  <v-chip v-if="pkg?.revisionOfName" size="x-small" color="info" variant="tonal" label class="mr-2"><v-icon start size="12">mdi-source-branch</v-icon>Revision of {{ pkg.revisionOfName }}</v-chip>
                  <v-chip v-if="pkg?.nextRevisionName" size="x-small" color="success" variant="tonal" label class="mr-2"><v-icon start size="12">mdi-source-branch-plus</v-icon>Next revision: {{ pkg.nextRevisionName }}</v-chip>
                  <v-btn v-if="can('package.compare')" size="small" variant="outlined" color="secondary" rounded="lg" class="mr-2" title="Compare this package with another package or revision" @click="emit('compare', props.pkg?.id)">
                    <v-icon start size="16">mdi-compare-horizontal</v-icon>Compare
                  </v-btn>
                  <v-btn v-if="canCreateRevision" size="small" variant="outlined" color="success" rounded="lg" class="mr-2" title="Create the next revision of this package as a new DDP" @click="openRevisionDialog">
                    <v-icon start size="16">mdi-source-branch-plus</v-icon>Create Revision
                  </v-btn>
                  <v-btn v-if="canEditProperties" size="small" variant="outlined" color="primary" rounded="lg" @click="editMode = true">
                    <v-icon start size="16">mdi-pencil</v-icon>Edit
                  </v-btn>
                </div>
                <div class="props-grid">
                  <div class="prop-item"><div class="prop-label">Package Name</div><div class="prop-value font-weight-bold">{{ form.name }}</div></div>
                  <div class="prop-item"><div class="prop-label">Title</div><div class="prop-value">{{ form.title }}</div></div>
                  <div class="prop-item"><div class="prop-label">Owner</div><div class="prop-value">{{ form.owner }}</div></div>
                  <div class="prop-item"><div class="prop-label">Status</div><div class="prop-value"><span class="status-chip-sm" :class="'st-' + statusKey"><span class="st-dot" />{{ currentState }}</span></div></div>
                  <div class="prop-item"><div class="prop-label">Revision</div><div class="prop-value">{{ form.revision }}</div></div>
                  <div class="prop-item"><div class="prop-label">Created</div><div class="prop-value">{{ form.createdDate }}</div></div>
                  <div class="prop-item"><div class="prop-label">Receiving Organization</div><div class="prop-value">{{ form.receivingOrg || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Consuming Application</div><div class="prop-value">{{ Array.isArray(form.consumingApp) ? form.consumingApp.join(', ') : form.consumingApp || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Source / Content Mode</div><div class="prop-value">{{ isMulti ? 'Multi Source' : 'Single Source' }} / {{ isAutomatic ? 'Automatic' : 'Manual' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Linked PLM Environments</div><div class="prop-value">
                    <template v-if="isAutomatic && pkgSources.length">
                      <v-chip v-for="s in pkgSources" :key="srcKey(s)" size="x-small" color="primary" variant="tonal" class="mr-1 mb-1">{{ sourceLabel(s) }}</v-chip>
                    </template>
                    <span v-else>-</span>
                  </div></div>
                  <div class="prop-item"><div class="prop-label">Package Level</div><div class="prop-value">{{ form.packageLevel || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Target Formats</div><div class="prop-value">{{ form.targetFormats.join(', ') || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Filter Parts by Org</div><div class="prop-value">{{ form.filterByOrg || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Modified</div><div class="prop-value">{{ form.modifiedDate || '-' }}</div></div>
                  <div class="prop-item prop-full"><div class="prop-label">Description</div><div class="prop-value">{{ form.description || '-' }}</div></div>
                </div>
              </template>

              <!-- Edit Mode -->
              <template v-else>
                <div class="d-flex align-center mb-4">
                  <div class="section-title mb-0"><v-icon size="18" color="primary" class="mr-2">mdi-pencil</v-icon>Edit Properties</div>
                </div>
                <v-form ref="propsForm">
                  <v-row dense>
                    <v-col cols="4"><v-text-field v-model="form.name" label="Package Name" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.title" label="Title *" density="compact" variant="outlined" :rules="[v => !!v || 'Required']" /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.owner" label="Owner" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-text-field :model-value="currentState" label="Status" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.revision" label="Revision" density="compact" variant="outlined" /></v-col>
                    <v-col cols="4"><v-text-field v-model="form.createdDate" label="Created" density="compact" variant="outlined" disabled /></v-col>
                    <v-col cols="4"><v-select v-model="form.receivingOrg" label="Receiving Organization" :items="formOptions.supplierOrg" density="compact" variant="outlined" /></v-col>
                    <v-col cols="4"><v-select v-model="form.consumingApp" label="Consuming Application" :items="formOptions.consumingApp" density="compact" variant="outlined" multiple chips /></v-col>
                    <v-col cols="4"><v-select v-model="form.packageLevel" label="Package Level" :items="formOptions.packageLevel" density="compact" variant="outlined" clearable /></v-col>
                    <v-col cols="6"><v-select v-model="form.targetFormats" label="Target Formats *" :items="formOptions.targetFormats" density="compact" variant="outlined" multiple chips :rules="[v => v?.length > 0 || 'Required']" /></v-col>
                    <v-col cols="6"><v-select v-model="form.filterByOrg" label="Filter Parts by Org" :items="formOptions.filterByOrg" density="compact" variant="outlined" /></v-col>
                    <v-col cols="12"><v-textarea v-model="form.description" label="Description" density="compact" variant="outlined" rows="2" maxlength="256" /></v-col>
                  </v-row>
                </v-form>
                <div class="d-flex justify-end ga-2 mt-3">
                  <v-btn variant="outlined" rounded="lg" @click="cancelEdit">Cancel</v-btn>
                  <v-btn color="primary" variant="flat" rounded="lg" :loading="saving" @click="saveProperties">
                    <v-icon start>mdi-content-save</v-icon>Save
                  </v-btn>
                </div>
              </template>

            </div>
          </v-card>

          <!-- ══════════ Assignee: who works on this DDP in Draft / In Work ══════════ -->
          <v-card v-if="assigneeInfo && (assigneeInfo.hasAssignee || assigneeInfo.canChange)" variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#00897b" role="button" tabindex="0" :aria-expanded="openFrames.assignee ? 'true' : 'false'" @click="toggleFrame('assignee')" @keydown.enter.prevent="toggleFrame('assignee')" @keydown.space.prevent="toggleFrame('assignee')"><v-icon size="16" color="white" class="mr-2">mdi-account-arrow-right</v-icon>Assignee<v-chip v-if="assigneeInfo?.doneAt" size="x-small" color="white" variant="flat" class="ml-2" style="color:#2e7d32"><v-icon start size="12">mdi-check-circle</v-icon>Work done</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.assignee ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.assignee" class="tab-content">
              <template v-if="assigneeInfo.hasAssignee">
                <div class="props-grid">
                  <div class="prop-item"><div class="prop-label">Assignee user</div><div class="prop-value">{{ assigneeInfo.assigneeUserName || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Assignee user group</div><div class="prop-value">{{ assigneeInfo.assigneeGroupName || '-' }}</div></div>
                  <div class="prop-item"><div class="prop-label">Assigned by</div><div class="prop-value">{{ assigneeInfo.assignedBy || '-' }} <span v-if="assigneeInfo.assignedAt" class="text-grey text-caption">· {{ formatDate(assigneeInfo.assignedAt) }}</span></div></div>
                  <div class="prop-item prop-full"><div class="prop-label">Work instructions</div><div class="prop-value" style="white-space:pre-wrap">{{ assigneeInfo.instructions || '-' }}</div></div>
                  <div v-if="assigneeInfo.doneAt" class="prop-item prop-full">
                    <div class="prop-label">Work done</div>
                    <div class="prop-value"><v-icon size="16" color="success" class="mr-1">mdi-check-circle</v-icon><strong>{{ assigneeInfo.doneBy }}</strong> · {{ formatDate(assigneeInfo.doneAt) }}
                      <div style="white-space:pre-wrap">{{ assigneeInfo.doneComments }}</div></div>
                  </div>
                </div>
              </template>
              <div v-else class="text-body-2 text-grey mb-2">No assignee. Assign a user or a user group to work on this DDP; they are emailed your instructions once it is In Work.</div>

              <div v-if="assigneeError" class="text-error text-caption mt-2">{{ assigneeError }}</div>
              <div class="d-flex justify-end ga-2 mt-3">
                <v-btn v-if="assigneeInfo.canMarkDone" size="small" color="success" variant="flat" rounded="lg" @click="openDoneDialog">
                  <v-icon start size="16">mdi-check-circle-outline</v-icon>{{ assigneeInfo.doneAt ? 'Update work done' : 'Mark work done' }}
                </v-btn>
                <v-btn v-if="assigneeInfo.canChange" size="small" color="primary" variant="outlined" rounded="lg" @click="openAssigneeDialog">
                  <v-icon start size="16">mdi-account-edit-outline</v-icon>{{ assigneeInfo.hasAssignee ? 'Change assignee' : 'Assign' }}
                </v-btn>
              </div>
            </div>
          </v-card>

          <!-- Assign / change assignee -->
          <v-dialog v-model="assigneeDialog" max-width="560" persistent>
            <v-card rounded="lg">
              <v-toolbar color="teal-darken-1" density="compact" flat><v-toolbar-title class="text-body-1">Assignee</v-toolbar-title></v-toolbar>
              <v-card-text class="pt-4">
                <div class="text-body-2 mb-3">The assignee can work on this DDP while it is in Draft or In Work. They are emailed your instructions once it is In Work.</div>
                <v-autocomplete v-model="assigneeForm.userId" :items="assigneeUsers" item-title="label" item-value="id" label="Assignee user" prepend-inner-icon="mdi-account-outline" clearable density="compact" variant="outlined" class="mb-2" />
                <v-autocomplete v-model="assigneeForm.groupId" :items="assigneeGroups" item-title="label" item-value="id" label="Assignee user group" prepend-inner-icon="mdi-account-multiple-outline" clearable density="compact" variant="outlined" class="mb-2" no-data-text="No Assignee user groups in this program. Create one in User Groups (type Assignee)." />
                <v-textarea
                  v-if="assigneeForm.userId || assigneeForm.groupId" v-model="assigneeForm.instructions"
                  label="Work instructions for the assignee *" maxlength="2000" counter rows="4" density="compact" variant="outlined"
                  :rules="[v => (v || '').trim().length >= 10 || 'Enter the work instructions (at least 10 characters)']"
                />
                <v-alert v-else-if="assigneeInfo?.hasAssignee" type="warning" variant="tonal" density="compact">Saving without a user or a group removes the assignee.</v-alert>
                <v-alert v-if="assigneeDialogError" type="error" variant="tonal" density="compact" class="mt-2">{{ assigneeDialogError }}</v-alert>
                <v-alert v-for="w in assigneeWarnings" :key="w" type="warning" variant="tonal" density="compact" class="mt-2">{{ w }}</v-alert>
              </v-card-text>
              <v-card-actions class="px-4 pb-4">
                <v-spacer />
                <v-btn variant="outlined" :disabled="assigneeSaving" @click="assigneeDialog = false">Close</v-btn>
                <v-btn color="primary" variant="flat" :loading="assigneeSaving" :disabled="!assigneeFormValid" @click="saveAssignee">
                  <v-icon start>mdi-content-save</v-icon>Save
                </v-btn>
              </v-card-actions>
            </v-card>
          </v-dialog>

          <!-- Work done: the assignee adds comments for the owner -->
          <v-dialog v-model="doneDialog" max-width="520" persistent>
            <v-card rounded="lg">
              <v-toolbar color="success" density="compact" flat><v-toolbar-title class="text-body-1">Work done</v-toolbar-title></v-toolbar>
              <v-card-text class="pt-4">
                <div class="text-body-2 mb-3">Add your comments about the work you did. The DDP owner gets an email.</div>
                <v-textarea v-model="doneComments" label="Comments *" maxlength="2000" counter rows="4" density="compact" variant="outlined" autofocus />
                <v-alert v-if="doneError" type="error" variant="tonal" density="compact" class="mt-2">{{ doneError }}</v-alert>
              </v-card-text>
              <v-card-actions class="px-4 pb-4">
                <v-spacer />
                <v-btn variant="outlined" :disabled="doneSaving" @click="doneDialog = false">Cancel</v-btn>
                <v-btn color="success" variant="flat" :loading="doneSaving" :disabled="doneComments.trim().length < 5" @click="saveDone">
                  <v-icon start>mdi-check</v-icon>Submit
                </v-btn>
              </v-card-actions>
            </v-card>
          </v-dialog>
          <!-- ══════════ SECTION 2: Workflow ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#3949ab" role="button" tabindex="0" :aria-expanded="openFrames.workflow ? 'true' : 'false'" @click="toggleFrame('workflow')" @keydown.enter.prevent="toggleFrame('workflow')" @keydown.space.prevent="toggleFrame('workflow')"><v-icon size="16" color="white" class="mr-2">mdi-state-machine</v-icon>Workflow<v-spacer /><v-icon size="20" color="white">{{ openFrames.workflow ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.workflow" class="tab-content">
              <!-- State diagram: main path, rework / re-route loops, obsolete and re-exchange paths -->
              <WorkflowDiagram
                class="mb-3"
                :current="currentState"
                :transitions="workflowTransitions"
                :re-exchange-count="reExchangeCount"
                :route-count="approvalRoutes.length"
              />

              <!-- Promote / Demote -->
              <div class="d-flex align-center ga-3">
                <v-btn v-if="demoteTarget && canDemote" variant="outlined" color="warning" rounded="lg" :loading="transitioning" @click="doTransition(demoteTarget)">
                  <v-icon start>mdi-arrow-left</v-icon>Demote to {{ demoteTarget }}
                </v-btn>
                <v-spacer />
                <v-btn v-if="canObsoleteWithoutExchange" variant="outlined" color="error" rounded="lg" :disabled="transitioning" @click="openObsoleteDialog">
                  <v-icon start>mdi-archive-cancel-outline</v-icon>Obsolete without Exchange
                </v-btn>
                <v-btn v-if="promoteTarget && canPromote" variant="flat" :color="promoteTarget === 'Obsolete' ? 'error' : 'primary'" rounded="lg" :loading="transitioning" @click="onPromoteClick">
                  {{ promoteTarget === 'Obsolete' ? 'Mark Obsolete' : `Promote to ${promoteTarget}` }}<v-icon end>mdi-arrow-right</v-icon>
                </v-btn>
              </div>
              <v-alert v-if="revisionDone" type="success" variant="tonal" density="compact" class="mt-3" closable @click:close="revisionDone = ''">{{ revisionDone }}</v-alert>
              <v-alert v-if="transError && !obsoleteDialog && !releaseDialog" type="error" variant="tonal" density="compact" class="mt-3" closable @click:close="transError = ''">{{ transError }}</v-alert>

              <!-- Create revision of a Released / Obsolete package: the user picks what is carried over -->
              <v-dialog v-model="revisionDialog" max-width="760" persistent scrollable :z-index="2600">
                <v-card rounded="lg">
                  <v-toolbar color="success" density="compact" flat>
                    <v-icon class="ml-3" color="white">mdi-source-branch-plus</v-icon>
                    <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Create revision of {{ form.name || pkg?.name }}</v-toolbar-title>
                  </v-toolbar>
                  <v-card-text class="pt-4" style="max-height:65vh">
                    <div class="text-body-2 mb-3">
                      <b>{{ form.name || pkg?.name }}</b> is {{ currentState }}, so it is not changed. A new DDP is created as revision
                      <b>{{ nextRevisionLabel }}</b>, starts In Work and is owned by you. Receiver, consuming application, level, formats and PLM sources are copied. Choose what else to carry over.
                    </div>
                    <v-text-field v-model="revisionTitle" label="Title" density="compact" variant="outlined" class="mb-2" />
                    <v-textarea v-model="revisionReason" label="Reason for the revision" density="compact" variant="outlined" rows="2" auto-grow maxlength="500" counter="500" class="mb-3" />

                    <div class="d-flex align-center mb-1">
                      <div class="text-subtitle-2 font-weight-bold">Package contents ({{ revisionContentIds.length }} of {{ packageContents.length }})</div>
                      <v-spacer />
                      <v-btn size="x-small" variant="text" @click="revisionContentIds = packageContents.map(c => c.Id)">All</v-btn>
                      <v-btn size="x-small" variant="text" @click="revisionContentIds = []">None</v-btn>
                    </div>
                    <div v-if="!packageContents.length" class="text-caption text-grey mb-3">This package has no contents.</div>
                    <div v-else class="rev-list mb-3">
                      <v-checkbox v-for="c in packageContents" :key="c.Id" v-model="revisionContentIds" :value="c.Id" density="compact" hide-details>
                        <template #label><span class="text-body-2"><b>{{ c.Name }}</b> <span class="text-grey">{{ c.Title }} · Rev {{ c.Revision || '-' }} · {{ c.ContentType }}</span></span></template>
                      </v-checkbox>
                    </div>

                    <div class="d-flex align-center mb-1">
                      <div class="text-subtitle-2 font-weight-bold">Uploaded files ({{ revisionFileIds.length }} of {{ uploadedFiles.length }})</div>
                      <v-spacer />
                      <v-btn size="x-small" variant="text" @click="revisionFileIds = uploadedFiles.map(f => f.Id)">All</v-btn>
                      <v-btn size="x-small" variant="text" @click="revisionFileIds = []">None</v-btn>
                    </div>
                    <div v-if="!uploadedFiles.length" class="text-caption text-grey">This package has no uploaded files.</div>
                    <div v-else class="rev-list">
                      <v-checkbox v-for="f in uploadedFiles" :key="f.Id" v-model="revisionFileIds" :value="f.Id" density="compact" hide-details>
                        <template #label><span class="text-body-2">{{ f.FileName }} <span class="text-grey">{{ formatFileSize(f.FileSize) }} · {{ f.FileFormat }}</span></span></template>
                      </v-checkbox>
                    </div>
                    <v-alert v-if="revisionError" type="error" variant="tonal" density="compact" class="mt-3">{{ revisionError }}</v-alert>
                  </v-card-text>
                  <v-card-actions class="px-4 pb-4">
                    <v-spacer />
                    <v-btn variant="outlined" rounded="lg" :disabled="revisionBusy" @click="revisionDialog = false">Cancel</v-btn>
                    <v-btn variant="flat" color="success" rounded="lg" :loading="revisionBusy" :disabled="!revisionTitle.trim()" @click="confirmRevision">
                      <v-icon start>mdi-check</v-icon>Create revision {{ nextRevisionLabel }}
                    </v-btn>
                  </v-card-actions>
                </v-card>
              </v-dialog>

              <!-- Comment dialog: System Admin releases from In Approval without an approval route -->
              <v-dialog v-model="releaseDialog" max-width="520" persistent>
                <v-card rounded="lg">
                  <v-toolbar color="primary" density="compact" flat>
                    <v-icon class="ml-3" color="white">mdi-check-decagram</v-icon>
                    <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Release without approval route</v-toolbar-title>
                  </v-toolbar>
                  <v-card-text class="pt-4">
                    <div class="text-body-2 mb-3">
                      Packages are normally released when their approval route completes. As System Admin you can release
                      <b>{{ form.name || pkg?.name }}</b> directly. The comment is saved in the package workflow and history.
                    </div>
                    <v-textarea v-model="releaseComment" label="Comment *" variant="outlined" rows="3" auto-grow counter="500" maxlength="500"
                                :rules="[v => (v || '').trim().length >= OBSOLETE_REASON_MIN || `At least ${OBSOLETE_REASON_MIN} characters`]" autofocus />
                    <v-alert v-if="transError" type="error" variant="tonal" density="compact" class="mt-2">{{ transError }}</v-alert>
                  </v-card-text>
                  <v-card-actions class="px-4 pb-4">
                    <v-spacer />
                    <v-btn variant="outlined" rounded="lg" :disabled="transitioning" @click="releaseDialog = false">Cancel</v-btn>
                    <v-btn variant="flat" color="primary" rounded="lg" :loading="transitioning" :disabled="!releaseCommentValid" @click="confirmDirectRelease">
                      <v-icon start>mdi-check</v-icon>Release
                    </v-btn>
                  </v-card-actions>
                </v-card>
              </v-dialog>

              <!-- Reason dialog: Released -> Obsolete without Exchange -->
              <v-dialog v-model="obsoleteDialog" max-width="520" persistent>
                <v-card rounded="lg">
                  <v-toolbar color="error" density="compact" flat>
                    <v-icon class="ml-3" color="white">mdi-archive-cancel-outline</v-icon>
                    <v-toolbar-title class="text-white text-body-1 font-weight-bold ml-2">Obsolete without Exchange</v-toolbar-title>
                  </v-toolbar>
                  <v-card-text class="pt-4">
                    <div class="text-body-2 mb-3">
                      <b>{{ form.name || pkg?.name }}</b> is Released and has not been sent to the supplier.
                      Marking it Obsolete skips the Exchange step and cannot be undone. The reason is saved in the package workflow and history.
                    </div>
                    <v-textarea
                      v-model="obsoleteReason"
                      label="Reason for obsoleting without Exchange *"
                      variant="outlined"
                      rows="3"
                      auto-grow
                      counter="500"
                      maxlength="500"
                      :rules="[v => (v || '').trim().length >= OBSOLETE_REASON_MIN || `At least ${OBSOLETE_REASON_MIN} characters`]"
                      autofocus
                    />
                    <v-alert v-if="transError" type="error" variant="tonal" density="compact" class="mt-2">{{ transError }}</v-alert>
                  </v-card-text>
                  <v-card-actions class="px-4 pb-4">
                    <v-spacer />
                    <v-btn variant="outlined" rounded="lg" :disabled="transitioning" @click="obsoleteDialog = false">Cancel</v-btn>
                    <v-btn variant="flat" color="error" rounded="lg" :loading="transitioning" :disabled="!obsoleteReasonValid" @click="confirmObsoleteWithoutExchange">
                      <v-icon start>mdi-check</v-icon>Mark Obsolete
                    </v-btn>
                  </v-card-actions>
                </v-card>
              </v-dialog>

            </div>
          </v-card>

          <!-- ══════════ SECTION 3: Package Contents ══════════ -->
          <v-card v-if="isAutomatic" variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#2e7d32" role="button" tabindex="0" :aria-expanded="openFrames.contents ? 'true' : 'false'" @click="toggleFrame('contents')" @keydown.enter.prevent="toggleFrame('contents')" @keydown.space.prevent="toggleFrame('contents')"><v-icon size="16" color="white" class="mr-2">mdi-format-list-bulleted-type</v-icon>Contents <v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ packageContents.length }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.contents ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.contents" class="tab-content">

              <!-- Search toolbar (only for owners/admins) -->
              <!-- One search row per PLM environment linked to the package (read-only source) -->
              <template v-if="canEditContents">
                <div v-for="src in pkgSources" :key="src.platform + '|' + src.server" class="d-flex align-center ga-2 mb-3">
                  <v-text-field
                    v-if="isMulti"
                    :model-value="sourceLabel(src)"
                    label="PLM Platform"
                    prepend-inner-icon="mdi-cloud-outline"
                    density="compact"
                    variant="solo-filled"
                    flat
                    hide-details
                    readonly
                    bg-color="grey-lighten-4"
                    style="max-width:230px"
                  />
                  <v-text-field
                    v-model="searchText[srcKey(src)]"
                    :placeholder="isCameo(src) ? 'Search item by title or name from MBSE / CAMEO' : `Search item by title or name from 3DX${src.server ? ' (' + src.server + ')' : ''}`"
                    prepend-inner-icon="mdi-magnify"
                    density="compact"
                    variant="outlined"
                    hide-details
                    clearable
                    style="max-width: 400px"
                    :disabled="!has3DXAccess"
                    @keyup.enter="runSourceSearch(src)"
                  />
                  <v-select
                    v-if="!isCameo(src)"
                    v-model="searchPartType"
                    :items="partTypeOptions"
                    density="compact"
                    variant="solo-filled"
                    flat
                    hide-details
                    bg-color="grey-lighten-4"
                    style="max-width:110px"
                    class="search-part-type"
                    :disabled="!has3DXAccess"
                  />
                  <v-btn v-if="!isCameo(src)" color="primary" variant="flat" size="small" rounded="lg" :loading="searchingParts && activeSourceKey === srcKey(src)" :disabled="!has3DXAccess" @click="runSourceSearch(src)">
                    <v-icon start size="16">mdi-cloud-search</v-icon>Search 3DX
                  </v-btn>
                  <v-btn v-else color="deep-purple" variant="flat" size="small" rounded="lg" :loading="searchingMBSE" :disabled="!has3DXAccess" @click="runSourceSearch(src)">
                    <v-icon start size="16">mdi-sitemap</v-icon>Search MBSE / Cameo
                  </v-btn>
                </div>
              </template>
              <!-- Info: no 3DX access -->
              <v-alert v-if="hasWriteAccess && !has3DXAccess" type="info" variant="tonal" density="compact" class="mb-3" rounded="lg">
                <v-icon start size="16">mdi-information</v-icon>3DX Search and Model Type features are disabled — you don't have a 3DX Application user account.
              </v-alert>

              <!-- Search results (select to add) -->
              <v-card v-if="searchResults.length > 0" variant="outlined" rounded="lg" class="mb-4">
                <div class="pa-3 d-flex align-center bg-grey-lighten-4">
                  <v-icon size="16" color="primary" class="mr-2">mdi-format-list-checks</v-icon>
                  <span class="text-body-2 font-weight-bold">Search Results — select to add</span>
                  <v-spacer />
                  <v-text-field v-model="searchResultsFilter" placeholder="Filter results..." prepend-inner-icon="mdi-filter-outline" density="compact" variant="solo-filled" flat hide-details clearable bg-color="white" class="mx-2" style="max-width:200px;font-size:11px" />
                  <v-chip size="x-small" color="primary" variant="tonal" class="mr-2">{{ searchResults.length }}</v-chip>
                  <v-btn size="x-small" variant="text" @click="searchResults = []; searchResultsFilter = ''">Clear</v-btn>
                </div>
                <v-data-table
                  :headers="searchHeaders"
                  :items="searchResults"
                  :search="searchResultsFilter"
                  density="compact"
                  :items-per-page="10"
                  hover
                  class="search-results-table"
                >
                  <template #item.actions="{ item: row }">
                    <v-btn size="x-small" color="success" variant="flat" rounded="lg" @click.stop="addContentFromSearch(row)">
                      <v-icon start size="14">mdi-plus-circle</v-icon>Add
                    </v-btn>
                  </template>
                </v-data-table>
              </v-card>

              <v-alert v-if="transError" type="error" variant="tonal" density="compact" class="mb-3" closable @click:close="transError = ''">{{ transError }}</v-alert>

              <!-- Existing contents table (always visible) -->
              <div class="d-flex align-center mb-2">
                <div class="section-title mb-0"><v-icon size="16" color="secondary" class="mr-2">mdi-package-variant</v-icon>Package Contents</div>
              </div>

              <!-- Manual add row form -->
              <v-card v-if="showManualAdd" variant="outlined" rounded="lg" class="pa-3 mb-3" style="border-color:#0288d1">
                <div class="text-caption font-weight-bold text-primary mb-2"><v-icon size="14" class="mr-1">mdi-pencil-plus</v-icon>Add Content Manually</div>
                <v-row dense>
                  <v-col cols="3"><v-text-field v-model="manualRow.name" label="Name *" density="compact" variant="outlined" placeholder="e.g. prd-12345" /></v-col>
                  <v-col cols="3"><v-text-field v-model="manualRow.title" label="Title" density="compact" variant="outlined" /></v-col>
                  <v-col cols="2"><v-select v-model="manualRow.contentType" :items="has3DXAccess ? ['VPMReference','Document','Representation','Requirement Specification','MBSE / CAMEO'] : ['MBSE / CAMEO']" label="Type" density="compact" variant="outlined" /></v-col>
                  <v-col cols="1"><v-text-field v-model="manualRow.revision" label="Rev" density="compact" variant="outlined" /></v-col>
                  <v-col cols="2"><v-text-field v-model="manualRow.owner" label="Owner" density="compact" variant="outlined" /></v-col>
                  <v-col cols="1" class="d-flex align-center">
                    <v-btn color="success" variant="flat" size="small" rounded="lg" :disabled="!manualRow.name?.trim()" @click="saveManualRow">
                      <v-icon size="16">mdi-check</v-icon>
                    </v-btn>
                  </v-col>
                </v-row>
                <v-row dense>
                  <v-col cols="3"><v-text-field v-model="manualRow.physicalId" label="Physical ID" density="compact" variant="outlined" /></v-col>
                  <v-col cols="2"><v-select v-model="manualRow.plmEnv" :items="has3DXAccess ? ['3DX PLM','MBSE','CAMEO'] : ['MBSE','CAMEO']" label="PLM Env" density="compact" variant="outlined" /></v-col>
                  <v-col cols="2"><v-text-field v-model="manualRow.maturity" label="Maturity" density="compact" variant="outlined" /></v-col>
                  <v-col cols="2"><v-text-field v-model="manualRow.exportImport" label="Delegation" density="compact" variant="outlined" placeholder="N/A" /></v-col>
                  <v-col cols="3"><v-text-field v-model="manualRow.sourceURL" label="Source URL" density="compact" variant="outlined" /></v-col>
                </v-row>
              </v-card>

              <!-- Info alert: some contents missing Model Type -->
              <v-alert
                v-if="packageContents.length > 0 && missingModelTypeCount > 0"
                type="info"
                variant="tonal"
                density="compact"
                class="mb-3"
                rounded="lg"
              >
                <strong>{{ missingModelTypeCount }}</strong> content{{ missingModelTypeCount > 1 ? 's' : '' }} {{ missingModelTypeCount > 1 ? 'do' : 'does' }} not have a Model Type selected.
                Please select a Model Type from the dropdown for each content to enable Model Manifest generation.
              </v-alert>

              <v-data-table
                :headers="contentHeaders"
                :items="packageContents"
                density="compact"
                :items-per-page="-1"
                hover
                class="contents-table"
                no-data-text="No contents added yet. Search for parts above to add them."
              >
                <template #item.PLMEnv="{ item }">
                  <v-chip v-if="item.PLMServerName" size="x-small" label variant="tonal"
                          :color="item.PLMPlatform === 'MBSE' ? 'deep-purple' : 'primary'">
                    <v-icon start size="12">{{ item.PLMPlatform === 'MBSE' ? 'mdi-sitemap' : 'mdi-cloud-outline' }}</v-icon>
                    {{ item.PLMPlatform === 'MBSE' ? 'MBSE' : '3DX' }} — {{ item.PLMServerName }}
                  </v-chip>
                  <span v-else class="text-caption">{{ item.PLMEnv || '—' }}</span>
                </template>
                <template #item.generateExport="{ item }">
                  <v-btn
                    v-if="item.PLMServerName && item.PLMPlatform !== 'MBSE' && item.PhysicalId"
                    size="x-small" color="primary" variant="tonal" rounded="lg"
                    :title="`Generate 3DXML / STEP on ${item.PLMServerName}`"
                    @click="emit('generate-export', { serverName: item.PLMServerName, packageId: props.pkg?.id || props.pkg?.Id, part: {
                      id: item.PhysicalId, name: item.Name, title: item.Title,
                      revision: item.Revision, type: item.ContentType, owner: item.Owner } })"
                  >
                    <v-icon start size="14">mdi-file-export-outline</v-icon>Generate
                  </v-btn>
                  <span v-else class="text-caption text-grey">—</span>
                </template>
                <template #item.ConsumingApp="{ item }">
                  <v-select
                    :model-value="item.ConsumingApp || null"
                    :items="consumingAppOptions"
                    density="compact"
                    variant="outlined"
                    hide-details
                    rounded="lg"
                    placeholder="Select..."
                    class="model-type-select"
                    @update:model-value="v => onConsumingAppChange(item, v)"
                  />
                </template>
                <template #item.SourceURL="{ item }">
                  <v-btn v-if="item.SourceURL" icon size="x-small" variant="text" color="primary" :href="item.SourceURL" target="_blank">
                    <v-icon size="16">mdi-open-in-new</v-icon>
                  </v-btn>
                  <span v-else class="text-grey">—</span>
                </template>
                <template #item.ModelType="{ item }">
                  <v-select
                    :model-value="item.ModelType || null"
                    :items="modelTypeOptions"
                    item-title="label"
                    item-value="value"
                    density="compact"
                    variant="outlined"
                    hide-details
                    rounded="lg"
                    placeholder="Select..."
                    class="model-type-select"
                    :disabled="!has3DXAccess"
                    @update:model-value="v => onModelTypeChange(item, v)"
                  >
                    <template #selection="{ item: selItem }">
                      <v-chip size="x-small" :color="manifestBtnColor(selItem.raw.value)" label class="font-weight-bold">
                        {{ selItem.raw.short }}
                      </v-chip>
                    </template>
                  </v-select>
                </template>
                <template #item.modelManifest="{ item }">
                  <v-btn
                    v-if="item.ModelType"
                    size="x-small"
                    :color="manifestBtnColor(item.ModelType)"
                    variant="tonal"
                    rounded="lg"
                    class="manifest-btn"
                    @click="generateManifest(item)"
                  >
                    <v-icon start size="14">{{ manifestBtnIcon(item.ModelType) }}</v-icon>
                    {{ manifestBtnLabel(item) }}
                  </v-btn>
                  <span v-else class="text-grey text-caption">Select type first</span>
                </template>
                <template #item.actions="{ item }">
                  <v-btn v-if="canEditContents" icon size="x-small" variant="text" color="error" @click="removeContent(item.Id)">
                    <v-icon size="16">mdi-delete-outline</v-icon>
                  </v-btn>
                </template>
              </v-data-table>

            </div>
          </v-card>

          <!-- ══════════ SECTION 4: Attachments ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#0288d1" role="button" tabindex="0" :aria-expanded="openFrames.attachments ? 'true' : 'false'" @click="toggleFrame('attachments')" @keydown.enter.prevent="toggleFrame('attachments')" @keydown.space.prevent="toggleFrame('attachments')"><v-icon size="16" color="white" class="mr-2">mdi-paperclip</v-icon>Attachments <v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ uploadedFiles.length }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.attachments ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.attachments" class="tab-content">
              <!-- Drop zone -->
              <div v-if="canUploadFiles" class="drop-zone" :class="{ 'drop-active': isDragging }" @dragenter.prevent="isDragging = true" @dragover.prevent="isDragging = true" @dragleave.prevent="isDragging = false" @drop.prevent="onDrop" @click="triggerFileInput">
                <input ref="fileInputEl" type="file" multiple hidden @change="onFileSelect" />
                <v-icon size="36" :color="isDragging ? 'primary' : 'grey-lighten-1'" class="mb-2">{{ isDragging ? 'mdi-cloud-upload' : 'mdi-cloud-upload-outline' }}</v-icon>
                <div class="drop-text"><span v-if="isDragging" class="text-primary font-weight-bold">Drop files here</span><span v-else>Drag & drop files here, or <strong class="text-primary" style="cursor:pointer">browse</strong></span></div>
                <div class="drop-hint">Supports any file type up to 2 GB</div>
              </div>

              <!-- Progress -->
              <div v-if="uploading" class="mt-3">
                <div class="d-flex align-center justify-space-between mb-1">
                  <span class="text-body-2 text-grey-darken-1">Uploading...</span>
                  <span class="text-body-2 font-weight-bold text-primary">{{ uploadProgress }}%</span>
                </div>
                <v-progress-linear :model-value="uploadProgress" color="primary" height="6" rounded />
              </div>

              <!-- File list -->
              <div v-if="uploadedFiles.length > 0" class="file-list mt-3">
                <div v-for="f in uploadedFiles" :key="f.Id" class="file-row">
                  <v-icon size="18" :color="fileIconColor(f.FileFormat)" class="mr-2">{{ fileIcon(f.FileFormat) }}</v-icon>
                  <div class="file-info">
                    <div class="file-name">{{ f.FileName }}</div>
                    <div class="file-meta">{{ formatFileSize(f.FileSize) }} · {{ f.FileFormat }} · {{ f.UploadedBy || '' }} · {{ formatDate(f.UploadedAt) }}</div>
                  </div>
                  <v-btn v-if="isMdzipFile(f.FileName)" size="x-small" variant="tonal" color="deep-purple" rounded="lg" class="mr-2" :loading="mbseGraphLoading === f.Id" @click="openMbseGraph(f)">
                    <v-icon start size="14">mdi-graph-outline</v-icon>MBSE Graph
                  </v-btn>
                  <v-btn v-if="is3DFile(f.FileName) && has3DXAccess" size="x-small" variant="tonal" color="teal" rounded="lg" class="mr-2" :loading="viewer3dLoading === f.Id" @click="open3DViewer(f)">
                    <v-icon start size="14">mdi-cube-scan</v-icon>3D View
                  </v-btn>
                  <!-- 3DXML cannot be rendered in the CAD viewer: show the button disabled with a reason -->
                  <v-tooltip v-else-if="is3dxmlFile(f.FileName)" text="3D View supports STEP / STP files only. 3DXML cannot be viewed." location="top">
                    <template #activator="{ props: tip }">
                      <span v-bind="tip" class="mr-2">
                        <v-btn size="x-small" variant="tonal" color="grey" rounded="lg" disabled>
                          <v-icon start size="14">mdi-cube-off-outline</v-icon>3D View
                        </v-btn>
                      </span>
                    </template>
                  </v-tooltip>
                  <v-btn v-if="!isCadFile(f.FileName)" icon size="x-small" variant="text" color="primary" class="mr-1" @click="downloadFile(f.Id, f.FileName)"><v-icon size="16">mdi-download</v-icon></v-btn>
                  <v-btn v-if="!isCadFile(f.FileName)" icon size="x-small" variant="text" color="error" @click="removeFile(f.Id)"><v-icon size="16">mdi-delete-outline</v-icon></v-btn>
                </div>
              </div>
              <div v-else-if="!uploading" class="text-grey text-body-2 text-center py-6">No files uploaded yet.</div>
            </div>
          </v-card>

          <!-- ══════════ SECTION 5: Approval Routes ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#00838f" role="button" tabindex="0" :aria-expanded="openFrames.approvals ? 'true' : 'false'" @click="toggleFrame('approvals')" @keydown.enter.prevent="toggleFrame('approvals')" @keydown.space.prevent="toggleFrame('approvals')"><v-icon size="16" color="white" class="mr-2">mdi-check-decagram</v-icon>Approval Routes<v-spacer /><v-icon size="20" color="white">{{ openFrames.approvals ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.approvals" class="tab-content">

              <!-- Create Route Form -->
              <div class="d-flex align-center mb-4">
                <div class="section-title mb-0">Approval Routes</div>
                <v-spacer />
                <v-btn v-if="!showCreateRoute && canCreateRoute" size="small" variant="outlined" color="primary" rounded="lg" @click="openCreateRoute">
                  <v-icon start size="16">mdi-plus</v-icon>Create Route
                </v-btn>
              </div>

              <!-- Create Route Form -->
              <v-card v-if="showCreateRoute" variant="outlined" rounded="lg" class="pa-4 mb-4">
                <div class="text-subtitle-2 font-weight-bold mb-3">New Approval Route</div>
                <v-row dense>
                  <v-col cols="4"><v-text-field v-model="newRoute.title" label="Route Title *" density="compact" variant="outlined" /></v-col>
                  <v-col cols="4"><v-text-field v-model="newRoute.dueDate" label="Due Date" type="date" density="compact" variant="outlined" /></v-col>
                  <v-col cols="4">
                    <v-select v-model="newRoute.approvalMode" :items="['Any','All']" label="Route Approval Member" density="compact" variant="outlined" prepend-inner-icon="mdi-account-check" hint="Any = first action completes. All = wait for everyone." persistent-hint />
                  </v-col>
                  <v-col cols="12"><v-textarea v-model="newRoute.instructions" label="Instructions" density="compact" variant="outlined" rows="2" /></v-col>
                </v-row>

                <!-- Approval Group Selector -->
                <div class="text-subtitle-2 font-weight-bold mb-2 mt-2">
                  <v-icon size="16" class="mr-1" color="primary">mdi-account-multiple</v-icon>Select Approval Group (optional)
                </div>
                <div class="d-flex ga-2 mb-3">
                  <v-select
                    v-model="selectedApprovalGroup"
                    :items="approvalGroups"
                    item-title="label"
                    item-value="Id"
                    density="compact"
                    variant="outlined"
                    placeholder="Choose an approval group..."
                    prepend-inner-icon="mdi-account-group"
                    clearable
                    hide-details
                    style="flex:1"
                    return-object
                  />
                  <v-btn color="primary" variant="tonal" size="small" rounded="lg" :disabled="!selectedApprovalGroup" :loading="loadingGroupMembers" @click="loadGroupApprovers">
                    <v-icon start size="16">mdi-account-plus</v-icon>Load Members
                  </v-btn>
                </div>

                <div class="text-subtitle-2 font-weight-bold mb-2">Approvers (DL / User Name And Email)</div>

                <!-- Search users to add as approvers -->
                <div class="d-flex ga-2 mb-3">
                  <v-text-field v-model="approverSearch" label="Search users by name or email..." density="compact" variant="outlined" hide-details prepend-inner-icon="mdi-magnify" style="flex:1" @keyup.enter="searchApprovers" />
                  <v-btn color="primary" variant="tonal" size="small" rounded="lg" :loading="searchingApprovers" @click="searchApprovers">
                    <v-icon start size="16">mdi-account-search</v-icon>Search
                  </v-btn>
                </div>
                <!-- Search results -->
                <div v-if="approverSearchResults.length > 0" class="mb-3" style="max-height:120px;overflow-y:auto;border:1px solid #eee;border-radius:8px">
                  <div v-for="u in approverSearchResults" :key="u.Id" class="d-flex align-center pa-2" style="border-bottom:1px solid #f5f5f5;cursor:pointer" @click="addApproverFromSearch(u)">
                    <v-avatar size="24" color="#1565c0" class="mr-2"><span class="text-caption text-white font-weight-bold">{{ (u.FirstName||'')[0] }}{{ (u.LastName||'')[0] }}</span></v-avatar>
                    <div style="flex:1"><span class="text-body-2 font-weight-bold">{{ u.FirstName }} {{ u.LastName }}</span> <span class="text-caption text-grey ml-1">{{ u.Email }}</span></div>
                    <v-icon size="16" color="success">mdi-plus-circle</v-icon>
                  </div>
                </div>

                <!-- Approver list -->
                <div v-for="(a, idx) in newRoute.approvers" :key="idx" class="d-flex ga-2 mb-2">
                  <v-text-field v-model="a.name" label="Name" density="compact" variant="outlined" style="flex:1" />
                  <v-text-field v-model="a.email" label="Email" density="compact" variant="outlined" style="flex:1" />
                  <v-btn icon size="small" variant="text" color="error" @click="newRoute.approvers.splice(idx, 1)"><v-icon size="18">mdi-close</v-icon></v-btn>
                </div>
                <v-btn size="small" variant="text" color="primary" @click="newRoute.approvers.push({ name: '', email: '' })"><v-icon start size="16">mdi-plus</v-icon>Add Approver</v-btn>

                <!-- Validation hint -->
                <v-alert v-if="newRoute.approvers.filter(a => a.name?.trim() && a.email?.trim()).length === 0" type="info" variant="tonal" density="compact" class="mt-2">
                  <v-icon start size="16">mdi-information</v-icon>Add at least one approver with Name and Email to send for approval.
                </v-alert>

                <div class="d-flex justify-end ga-2 mt-3">
                  <v-btn variant="outlined" size="small" @click="showCreateRoute = false; routeError = ''">Cancel</v-btn>
                  <v-btn color="primary" variant="flat" size="small" :loading="creatingRoute" :disabled="newRoute.approvers.filter(a => a.name?.trim() && a.email?.trim()).length === 0 || !newRoute.title?.trim()" @click="createRoute"><v-icon start size="16">mdi-send</v-icon>Send for Approval</v-btn>
                </div>

                <!-- Route creation errors -->
                <v-alert v-if="routeError" type="error" variant="tonal" density="compact" class="mt-3" closable @click:close="routeError = ''">{{ routeError }}</v-alert>
              </v-card>

              <!-- Route creation success -->
              <v-alert v-if="routeSuccess" type="success" variant="tonal" density="compact" class="mb-3" closable @click:close="routeSuccess = ''">
                <v-icon start>mdi-check-circle</v-icon>{{ routeSuccess }}
              </v-alert>

              <!-- Existing Routes -->
              <v-progress-linear v-if="loadingApprovals" indeterminate color="primary" height="2" />
              <div v-if="approvalRoutes.length === 0 && !loadingApprovals && !showCreateRoute" class="text-grey text-body-2 text-center py-6">
                No approval routes created yet.
              </div>

              <div v-for="route in approvalRoutes" :key="route.Id" class="route-card mb-3">
                <div class="route-header">
                  <div>
                    <div class="route-name">{{ route.RouteName }} — {{ route.RouteTitle || 'Untitled' }}</div>
                    <div class="route-meta">Created by {{ route.CreatedByName }} · {{ formatDate(route.CreatedAt) }}</div>
                  </div>
                  <div class="d-flex align-center ga-2">
                    <v-chip size="x-small" :color="route.ApprovalMode === 'All' ? 'primary' : 'teal'" variant="tonal" label>{{ route.ApprovalMode || 'Any' }}</v-chip>
                    <v-chip size="x-small" :color="route.RouteStatus === 'Active' ? 'warning' : route.RouteStatus === 'Completed' ? 'success' : 'grey'" variant="flat" label>{{ route.RouteStatus }}</v-chip>
                    <v-btn v-if="route.RouteStatus === 'Active' && canCancelRoute(route)" icon size="x-small" variant="text" color="error" @click="openActionDialog(route.Id, 'Cancel')"><v-icon size="16">mdi-cancel</v-icon></v-btn>
                  </div>
                </div>
                <div v-if="route.Instructions" class="route-instructions">{{ route.Instructions }}</div>

                <!-- Tasks -->
                <div class="task-list">
                  <div v-for="task in route.tasks" :key="task.Id" class="task-row">
                    <v-icon size="18" :color="taskIconColor(task.TaskStatus)" class="mr-2">{{ taskIcon(task.TaskStatus) }}</v-icon>
                    <div class="task-info">
                      <div class="task-name">{{ task.ApproverName }} <span class="text-grey">({{ task.ApproverEmail }})</span></div>
                      <div v-if="task.Comments" class="task-comments">"{{ task.Comments }}"</div>
                      <div class="task-meta">{{ task.TaskStatus }}{{ task.ActionDate ? ' · ' + formatDate(task.ActionDate) : '' }}</div>
                    </div>
                    <div v-if="task.TaskStatus === 'Pending' && canActOnTask(task)" class="task-actions">
                      <v-btn size="x-small" variant="flat" color="success" rounded="lg" class="mr-1" @click="openActionDialog(task.Id, 'Approved')"><v-icon start size="14">mdi-check</v-icon>Approve</v-btn>
                      <v-btn size="x-small" variant="outlined" color="error" rounded="lg" @click="openActionDialog(task.Id, 'Rejected')"><v-icon start size="14">mdi-close</v-icon>Reject</v-btn>
                    </div>
                  </div>
                </div>
              </div>

            </div>
          </v-card>

          <!-- ══════════ SECTION 6: History (last) ══════════ -->
          <v-card variant="outlined" rounded="lg" class="section-frame mb-4 mx-4">
            <div class="section-frame-header frame-toggle" style="background:#616161" role="button" tabindex="0" :aria-expanded="openFrames.history ? 'true' : 'false'" @click="toggleFrame('history')" @keydown.enter.prevent="toggleFrame('history')" @keydown.space.prevent="toggleFrame('history')"><v-icon size="16" color="white" class="mr-2">mdi-history</v-icon>History <v-chip size="x-small" class="ml-2" color="white" variant="outlined">{{ workflowHistory.length }}</v-chip><v-spacer /><v-icon size="20" color="white">{{ openFrames.history ? 'mdi-chevron-up' : 'mdi-chevron-down' }}</v-icon></div>
            <div v-show="openFrames.history" class="tab-content">
              <v-progress-linear v-if="loadingHistory" indeterminate color="primary" height="2" />
              <div v-if="workflowHistory.length === 0 && !loadingHistory" class="text-grey text-body-2 text-center py-6">No history yet.</div>
              <div v-else class="history-list">
                <div v-for="h in workflowHistory" :key="h.Id" class="history-item">
                  <div class="hist-icon" :class="histIconClass(h.Action)"><v-icon size="14" color="white">{{ histIcon(h.Action) }}</v-icon></div>
                  <div class="hist-body">
                    <div class="hist-text"><strong>{{ h.UserName || 'System' }}</strong> · {{ histLabel(h.Action) }}</div>
                    <div v-if="h.Detail" class="hist-detail">{{ h.Detail }}</div>
                    <div class="hist-meta">{{ formatDate(h.CreatedAt) }}</div>
                  </div>
                </div>
              </div>
            </div>
          </v-card>

        <!-- Action comment dialog (Approve / Reject / Cancel) -->
        <v-dialog v-model="actionDialog.show" max-width="440" persistent :z-index="3500">
          <v-card rounded="lg" class="pa-5">
            <div class="d-flex align-center mb-3">
              <v-icon :color="actionDialog.color" class="mr-2">{{ actionDialog.icon }}</v-icon>
              <div class="text-subtitle-1 font-weight-bold">{{ actionDialog.title }}</div>
            </div>
            <v-textarea v-model="actionDialog.comments" :label="actionDialog.label" density="compact" variant="outlined" rows="3" :rules="[v => !!v?.trim() || 'Comments are required']" />
            <div class="d-flex justify-end ga-2 mt-3">
              <v-btn variant="outlined" size="small" rounded="lg" @click="actionDialog.show = false">Cancel</v-btn>
              <v-btn :color="actionDialog.color" variant="flat" size="small" rounded="lg" :disabled="!actionDialog.comments?.trim()" @click="confirmAction">
                <v-icon start size="14">{{ actionDialog.icon }}</v-icon>OK
              </v-btn>
            </div>
          </v-card>
        </v-dialog>
      </v-card-text>
    </v-card>
  </v-dialog>

  <!-- ══════════ MBSE Graph Popup ══════════ -->
  <SearchProgressCard
    :model-value="searchCard.show"
    :phase="searchCard.phase"
    :platform="searchCard.platform"
    :server="searchCard.server"
    :steps="searchCard.steps"
    :error="searchCard.error"
    @submit="onCardSubmit"
    @cancel="onCardCancel"
  />

  <v-dialog v-model="mbseGraphDialog" max-width="95vw" scrollable :z-index="3000">
    <v-card class="mbse-graph-card" style="height: 90vh; background: #f0f4f8">
      <!-- Header -->
      <v-toolbar color="primary" density="compact" flat style="background:linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%) !important">
        <v-icon class="ml-3" color="deep-purple-lighten-2">mdi-graph-outline</v-icon>
        <v-toolbar-title class="text-white text-body-2 font-weight-bold ml-2">
          MBSE Data Model — {{ mbseGraphFileName }}
        </v-toolbar-title>
        <v-spacer />
        <!-- Search -->
        <v-text-field
          v-model="mbseSearch"
          prepend-inner-icon="mdi-magnify"
          placeholder="Search nodes..."
          density="compact"
          variant="solo-filled"
          flat
          hide-details
          clearable
          bg-color="rgba(255,255,255,0.08)"
          style="max-width: 200px; color: #ccc"
          class="mr-2"
        />
        <!-- Domain toggles -->
        <v-chip
          v-for="d in mbseGraphDomains"
          :key="'md-' + d"
          :color="mbseHiddenDomains.has(d) ? 'grey' : mbseDomainColor(d)"
          :variant="mbseHiddenDomains.has(d) ? 'outlined' : 'flat'"
          size="x-small"
          label
          class="mr-1"
          @click="toggleMbseDomain(d)"
        >{{ d }}</v-chip>
        <v-spacer />
        <!-- Layout toggle -->
        <v-btn-toggle v-model="mbseLayoutMode" mandatory density="compact" rounded="lg" class="mr-2" style="background:rgba(255,255,255,.15)">
          <v-btn value="grid" size="small" title="Column Grid" style="background:rgba(255,255,255,.9);color:#005685"><v-icon size="16">mdi-view-column-outline</v-icon></v-btn>
          <v-btn value="force" size="small" title="Force Layout" style="background:rgba(255,255,255,.9);color:#005685"><v-icon size="16">mdi-blur</v-icon></v-btn>
        </v-btn-toggle>
        <div class="d-flex ga-1 mr-2">
          <v-btn size="small" rounded="lg" style="background:rgba(255,255,255,.9);color:#005685;min-width:34px" @click="mbseZoomIn" title="Zoom In"><v-icon size="16">mdi-magnify-plus-outline</v-icon></v-btn>
          <v-btn size="small" rounded="lg" style="background:rgba(255,255,255,.9);color:#005685;min-width:34px" @click="mbseZoomOut" title="Zoom Out"><v-icon size="16">mdi-magnify-minus-outline</v-icon></v-btn>
          <v-btn size="small" rounded="lg" style="background:rgba(255,255,255,.9);color:#005685;min-width:34px" @click="mbseFitView" title="Fit to Screen"><v-icon size="16">mdi-fit-to-screen-outline</v-icon></v-btn>
        </div>
        <v-btn icon size="small" color="white" @click="mbseGraphDialog = false">
          <v-icon>mdi-close</v-icon>
        </v-btn>
      </v-toolbar>
      <!-- Graph canvas -->
      <v-card-text class="pa-0" style="height: calc(90vh - 48px); position: relative; overflow: hidden; background: radial-gradient(circle, rgba(84,179,214,0.18) 0%, transparent 70%), #f0f4f8">
        <svg ref="mbseSvgEl" width="100%" height="100%"></svg>
        <div v-if="mbseGraphLoading" class="d-flex align-center justify-center" style="position: absolute; inset: 0; background: rgba(240,244,248,.9)">
          <v-progress-circular indeterminate color="deep-purple-lighten-2" size="48" />
          <span class="text-grey-lighten-1 ml-3">Parsing MDZip model...</span>
        </div>
        <!-- Legend -->
        <div style="position: absolute; bottom: 12px; left: 12px; background: rgba(255,255,255,.95); padding: 10px 14px; border-radius: 8px; border: 1px solid #ddd; box-shadow: 0 2px 8px rgba(0,0,0,.08)">
          <div class="text-caption text-grey-darken-2 font-weight-bold mb-1">DOMAINS</div>
          <div v-for="d in mbseGraphDomains" :key="'mleg-' + d" class="d-flex align-center mb-1">
            <span style="display:inline-block;width:10px;height:10px;border-radius:2px;flex-shrink:0" :style="{ background: mbseDomainColor(d) }" />
            <span class="text-caption text-grey-darken-1 ml-2">{{ d }}</span>
          </div>
          <div class="text-caption text-grey-darken-2 font-weight-bold mt-2 mb-1">CONNECTIONS</div>
          <div v-for="rt in mbseGraphRelTypes" :key="'mleg-r-' + rt" class="d-flex align-center mb-1">
            <span style="display:inline-block;width:18px;height:3px;border-radius:1px;flex-shrink:0" :style="{ background: mbseEdgeColor(rt) }" />
            <span class="text-caption text-grey-darken-1 ml-2">{{ rt }}</span>
          </div>
          <div class="text-caption text-grey-darken-1 mt-1" style="color:#999">{{ mbseGraphData.nodes?.length || 0 }} nodes · {{ mbseGraphData.edges?.length || 0 }} edges</div>
        </div>
        <!-- Node detail -->
        <v-card v-if="mbseSelectedNode" style="position: absolute; top: 12px; right: 12px; background: rgba(255,255,255,.97); color: #333; border: 1px solid #ddd; max-width: 340px; box-shadow: 0 4px 16px rgba(0,0,0,.1)" elevation="8">
          <v-card-title class="d-flex align-center pa-3 pb-1">
            <span style="display:inline-block;width:10px;height:10px;border-radius:2px" :style="{ background: mbseDomainColor(mbseSelectedNode.domain) }" class="mr-2" />
            <span class="text-body-2 font-weight-bold" style="word-break: break-word; color: #333">{{ mbseSelectedNode.name }}</span>
            <v-spacer />
            <v-btn icon size="x-small" variant="text" color="grey" @click="mbseSelectedNode = null"><v-icon size="14">mdi-close</v-icon></v-btn>
          </v-card-title>
          <v-card-text class="pa-3 pt-1" style="color: #555">
            <v-chip :color="mbseDomainColor(mbseSelectedNode.domain)" size="x-small" label class="mb-2">{{ mbseSelectedNode.domain }}</v-chip>
            <div v-if="mbseSelectedNode.description" class="text-caption text-grey mb-2" style="max-height: 80px; overflow-y: auto">{{ mbseSelectedNode.description }}</div>
          </v-card-text>
        </v-card>
      </v-card-text>
    </v-card>
  </v-dialog>

  <!-- ══════════ 3D Viewer Popup ══════════ -->
  <v-dialog v-model="viewer3dDialog" max-width="95vw" scrollable :z-index="3000">
    <v-card style="height: 90vh; background: #f0f4f8">
      <v-toolbar color="primary" density="compact" flat style="background:linear-gradient(135deg, #003c5a 0%, #005685 50%, #0288d1 100%) !important">
        <v-icon class="ml-3" color="teal">mdi-cube-scan</v-icon>
        <v-toolbar-title class="text-white text-body-2 font-weight-bold ml-2">
          3D Viewer — {{ viewer3dFileName }}
        </v-toolbar-title>
        <v-spacer />
        <v-btn size="small" variant="tonal" :color="wireframe ? 'teal' : 'grey'" class="mr-1" title="Toggle Wireframe" @click="wireframe = !wireframe; updateWireframe()">
          <v-icon size="16">mdi-grid</v-icon>
        </v-btn>
        <v-btn size="small" variant="tonal" color="grey" class="mr-1" title="Reset Camera" @click="resetCamera()">
          <v-icon size="16">mdi-camera-retake</v-icon>
        </v-btn>
        <v-btn icon size="small" color="white" @click="viewer3dDialog = false; cleanup3D()">
          <v-icon>mdi-close</v-icon>
        </v-btn>
      </v-toolbar>
      <v-card-text class="pa-0" style="height: calc(90vh - 48px); position: relative; overflow: hidden">
        <div ref="viewer3dContainer" style="width: 100%; height: 100%"></div>
        <div v-if="viewer3dLoading" class="d-flex align-center justify-center" style="position: absolute; inset: 0; background: rgba(240,244,248,.9)">
          <v-progress-circular indeterminate color="teal" size="48" />
          <span class="text-grey-lighten-1 ml-3">Loading 3D model...</span>
        </div>
        <v-card v-if="productInfo3d" class="viewer3d-info" elevation="8" max-width="300">
          <v-card-text class="pa-3" style="color: #333; background: #fff">
            <div class="text-caption font-weight-bold text-teal mb-1">Product Info</div>
            <div v-for="(val, key) in productInfo3d" :key="key" class="text-caption" style="color: #999">
              <strong>{{ key }}:</strong> {{ val }}
            </div>
          </v-card-text>
        </v-card>
      </v-card-text>
    </v-card>
  </v-dialog>

</template>

<script setup>
import { showAlert } from '../composables/useDialog.js'
import { ref, reactive, computed, watch, nextTick, onBeforeUnmount } from 'vue'
import { authApi } from '../composables/useAuthApi.js'
import { formOptions, loadFormOptions } from '../composables/useFormOptions.js'
import { useRbac } from '../composables/useRbac.js'
import { onLiveChange } from '../composables/useLiveUpdates.js'
import * as d3 from 'd3'
import SearchProgressCard from './SearchProgressCard.vue'
import WorkflowDiagram from './WorkflowDiagram.vue'

const { can, canAssignee, role } = useRbac()
loadFormOptions()

const props = defineProps({ dialog: Boolean, pkg: Object, openRevision: Boolean })
const emit = defineEmits(['close', 'state-changed', 'generate-export', 'revision-created', 'compare'])

const allStates = ['Draft', 'In Work', 'In Approval', 'Released', 'Exchange', 'Obsolete']
const activeTab = ref('properties')
const transitioning = ref(false)
const transError = ref('')
const workflowHistory = ref([])
const workflowTransitions = ref([])
const loadingHistory = ref(false)
const validTransitions = ref([])
const uploadedFiles = ref([])
const uploading = ref(false)
const uploadProgress = ref(0)
const isDragging = ref(false)
const fileInputEl = ref(null)
const saving = ref(false)
const propsForm = ref(null)
const editMode = ref(false)
const approvalRoutes = ref([])
const loadingApprovals = ref(false)
const packageContents = ref([])
const contentSearch = ref('')
const searchResults = ref([])
const searchResultsFilter = ref('')
const searchPartType = ref('EBOM')
const partTypeOptions = [
  { title: 'EBOM', value: 'EBOM' },
  { title: 'MBOM', value: 'MBOM' },
  { title: 'MBOM-WP', value: 'MBOM-WP' }
]
const searchingParts = ref(false)
const searchingMBSE = ref(false)
const showManualAdd = ref(false)
const manualRow = reactive({
  name: '', title: '', contentType: 'VPMReference', revision: 'A', owner: '',
  physicalId: '', plmEnv: '3DX PLM', maturity: '', exportImport: 'N/A', sourceURL: ''
})

const modelTypeOptions = [
  { label: 'CAD Model', value: 'CADModel', short: 'CAD' },
  { label: 'Architecture Model', value: 'ArchitectureModel', short: 'Architecture' },
  { label: 'Requirement Model', value: 'RequirementModel', short: 'Requirement' },
  { label: 'Behavioral Model', value: 'BehavioralModel', short: 'Behavioral' }
]

const consumingAppOptions = ['3DX 2026x', 'MCS 2026x', 'DOORS', 'STEP', 'SC CONTROL TOWER SYSTEM']

const missingModelTypeCount = computed(() => {
  return packageContents.value.filter(c => !c.ModelType).length
})
const showCreateRoute = ref(false)
const creatingRoute = ref(false)
const routeError = ref('')
const approverSearch = ref('')
const approverSearchResults = ref([])
const searchingApprovers = ref(false)
const routeSuccess = ref('')
const newRoute = reactive({ title: '', dueDate: '', instructions: '', approvalMode: 'Any', approvers: [{ name: '', email: '' }] })
const approvalGroups = ref([])
const selectedApprovalGroup = ref(null)
const loadingGroupMembers = ref(false)
const rejectDialog = reactive({ show: false, taskId: null, comments: '' })
const actionDialog = reactive({ show: false, id: null, type: '', comments: '', title: '', label: '', color: '', icon: '' })

const contentHeaders = computed(() => {
  const base = [
    { title: 'Title', key: 'Title', width: 140 },
    { title: 'Type', key: 'ContentType', width: 80 },
    { title: 'Name', key: 'Name', width: 140 },
    { title: 'Revision', key: 'Revision', width: 55 },
    { title: 'Owner', key: 'Owner', width: 100 },
    { title: 'PLM Env', key: 'PLMEnv', width: 120 },
    { title: 'Consuming App', key: 'ConsumingApp', width: 140 },
    { title: 'URL', key: 'SourceURL', width: 60 },
    { title: 'Generate 3DXML / STEP', key: 'generateExport', sortable: false, width: 130 }
  ]
  if (has3DXAccess.value) {
    base.push({ title: 'Model Type', key: 'ModelType', width: 130 })
    base.push({ title: 'Model Manifest', key: 'modelManifest', sortable: false, width: 140 })
  }
  base.push({ title: 'Delegation', key: 'ExportImport', width: 70 })
  base.push({ title: '', key: 'actions', sortable: false, width: 40 })
  return base
})

const searchHeaders = [
  { title: 'ADD', key: 'actions', sortable: false, width: 60 },
  { title: 'Title', key: 'title', width: 180 },
  { title: 'Type', key: 'type', width: 110 },
  { title: 'Name', key: 'name', width: 180 },
  { title: 'Description', key: 'description', width: 160 },
  { title: 'Revision', key: 'revision', width: 70 },
  { title: 'Owner', key: 'owner', width: 100 },
  { title: 'Organization', key: 'organization', width: 100 },
  { title: 'Collab Space', key: 'collabspace', width: 100 },
  { title: 'PLM Env', key: 'plmEnv', width: 80 }
]

// ── Editable form ────────────────────────────────────────────────────
const form = reactive({
  name: '', title: '', owner: '', status: '', revision: '', createdDate: '', modifiedDate: '',
  receivingOrg: '', consumingApp: '', packageLevel: '', targetFormats: [],
  filterByOrg: '', description: ''
})

// ── Package source mode (Single/Multi, Automatic/Manual) ──
const isAutomatic = computed(() => (props.pkg?.contentMode || 'Automatic') === 'Automatic')
const isMulti = computed(() => (props.pkg?.sourceType || 'Single') === 'Multi')
const pkgSources = computed(() => {
  // Primary source of truth: PackagePLMEnvironments link table (from DB)
  const linked = props.pkg?.linkedEnvironments || []
  if (linked.length) {
    const rows = linked.map(l => ({ platform: l.Platform || '3DX', server: l.ServerName || '' }))
    return isMulti.value ? rows : rows.slice(0, 1)
  }
  try {
    const arr = JSON.parse(props.pkg?.sources || '[]')
    if (Array.isArray(arr) && arr.length) return arr
  } catch { /* fall through */ }
  return [{ platform: '3DX', server: props.pkg?.plmServerName || localStorage.getItem('plmServerName') || '' }]
})
const srcKey = (s) => `${s.platform}|${s.server || ''}`
const isCameo = (s) => ['MBSE', 'CAMEO'].includes(String(s.platform || '').toUpperCase())
const sourceLabel = (s) => isCameo(s)
  ? `Cameo / MBSE${s.server ? ' — ' + s.server : ''}`
  : `${s.platform} — ${s.server}`
const searchText = reactive({})
const activeSourceKey = ref('')
// Server the current search ran against; used to tag added content with its PLM env
const selectedServerName = ref('')

// ── Search progress card (Validating, Authenticated, Search API invoked) ──
const searchCard = reactive({ show: false, phase: 'progress', platform: '3DX', server: '', steps: [], error: '' })
let searchCardSrc = null
let searchCardTimer = null

function setCardSteps () {
  searchCard.steps = [
    { key: 'validate', label: 'Validating user on server', status: 'pending' },
    { key: 'authenticate', label: 'Authenticated on server', status: 'pending' },
    { key: 'search', label: 'Search API invoked', status: 'pending' }
  ]
}
function markStep (key, status) {
  const s = searchCard.steps.find(x => x.key === key)
  if (s) s.status = status
}
function closeSearchCard () {
  if (searchCardTimer) { clearTimeout(searchCardTimer); searchCardTimer = null }
  searchCard.show = false
  searchCardSrc = null
}

function runSourceSearch (src) {
  const text = (searchText[srcKey(src)] || '').trim()
  if (!text) { transError.value = 'Enter a search text.'; return }
  transError.value = ''
  activeSourceKey.value = srcKey(src)
  contentSearch.value = text
  selectedServerName.value = src.server || ''
  searchCardSrc = src
  searchCard.platform = isCameo(src) ? 'MBSE' : '3DX'
  searchCard.server = src.server || ''
  searchCard.error = ''
  setCardSteps()
  searchCard.show = true
  // 3DX and MBSE: ask for the user's own user name and password first (used for this search only, never stored)
  searchCard.phase = 'credentials'
}

function onCardCancel () { closeSearchCard() }
function onCardSubmit (creds) { return executeCardSearch(creds) }

async function executeCardSearch (creds) {
  const src = searchCardSrc
  if (!src) return
  searchCard.phase = 'progress'
  searchCard.error = ''
  setCardSteps()
  markStep('validate', 'active')
  // The server checks run in one request; show the steps in order while it runs
  const advance = setTimeout(() => { markStep('validate', 'done'); markStep('authenticate', 'active') }, 600)
  const advance2 = setTimeout(() => {
    if (searchCard.steps[1].status === 'active') { markStep('authenticate', 'done'); markStep('search', 'active') }
  }, 1800)

  const out = isCameo(src)
    ? await searchMBSECameo(src.server, creds)
    : await search3DXParts(src.server, creds)
  clearTimeout(advance); clearTimeout(advance2)

  if (out && out.ok) {
    searchCard.steps.forEach(s => { s.status = 'done' })
    searchCardTimer = setTimeout(closeSearchCard, 900)
    return
  }
  // Failed: mark the failing step, keep earlier steps done, show the message, then auto-close
  const order = ['validate', 'authenticate', 'search']
  const failAt = Math.max(0, order.indexOf(out?.stage || 'search'))
  searchCard.steps.forEach((s, i) => { s.status = i < failAt ? 'done' : (i === failAt ? 'error' : 'pending') })
  searchCard.error = out?.message || 'Search failed.'
  searchCardTimer = setTimeout(closeSearchCard, 4000)
}

function populateForm () {
  const p = props.pkg
  if (!p) return
  form.name = p.name || ''
  form.title = p.title || p.Title || ''
  form.owner = p.ownerName || p.owner || ''
  form.status = normalizeState(p.statusLabel || p.stateDisplay || p.current || 'Draft')
  form.revision = p.revision || 'A'
  form.createdDate = p.createdDate || ''
  form.modifiedDate = p.modifiedDate || ''
  form.receivingOrg = p.receiver || ''
  form.consumingApp = (p.consumingApp || '').split(',').map(s => s.trim()).filter(Boolean)
  form.packageLevel = p.packageLevel || p['Package Level'] || ''
  form.targetFormats = (p.format || p['Export Formats'] || '').split(',').map(s => s.trim()).filter(Boolean)
  form.filterByOrg = p.filterByOrg || p.collabspace || ''
  form.description = p.description || ''
}

const currentState = computed(() => normalizeState(form.status))
const statusKey = computed(() => ({ 'Draft':'draft','In Work':'preparing','In Approval':'review','Released':'ready','Exchange':'exchange','Obsolete':'sent' }[currentState.value] || 'draft'))
// Re-exchanges are logged in package history (RE_EXCHANGED), not in PackageWorkflow
const reExchangeCount = computed(() => workflowHistory.value.filter(h => String(h.Action || '').toUpperCase() === 'RE_EXCHANGED').length)
// Normal next step. From Released this is Exchange; Obsolete from Released is the separate "without Exchange" action below.
const promoteTarget = computed(() => {
  const list = validTransitions.value.filter(t => !(currentState.value === 'Released' && t.ToState === 'Obsolete'))
  return (list.find(t => t.Action === 'Promote') || list.find(t => t.Action === 'Obsolete'))?.ToState || null
})
// Released -> Obsolete without Exchange: leader, admin, sysadmin only, with a reason (also enforced by the backend)
const OBSOLETE_REASON_MIN = 10
const canObsoleteWithoutExchange = computed(() =>
  currentState.value === 'Released' &&
  ['leader', 'admin', 'sysadmin'].includes(currentUserRole.value) &&
  validTransitions.value.some(t => t.ToState === 'Obsolete'))
const obsoleteDialog = ref(false)
const obsoleteReason = ref('')
const obsoleteReasonValid = computed(() => obsoleteReason.value.trim().length >= OBSOLETE_REASON_MIN)
function openObsoleteDialog () { obsoleteReason.value = ''; transError.value = ''; obsoleteDialog.value = true }
async function confirmObsoleteWithoutExchange () {
  if (!obsoleteReasonValid.value) return
  const ok = await doTransition('Obsolete', obsoleteReason.value.trim())
  if (ok) obsoleteDialog.value = false
}
const demoteTarget = computed(() => validTransitions.value.find(t => t.Action === 'Demote')?.ToState || null)

// ── Revision of a Released / Obsolete package (creates a new DDP, this one stays as it is) ──
const canCreateRevision = computed(() =>
  ['Released', 'Exchange', 'Obsolete'].includes(currentState.value) && !props.pkg?.nextRevisionName && can('package.revise'))
const revisionDialog = ref(false)
const revisionBusy = ref(false)
const revisionError = ref('')
const revisionTitle = ref('')
const revisionReason = ref('')
const revisionContentIds = ref([])
const revisionFileIds = ref([])
const nextRevisionLabel = computed(() => {
  const r = String(form.revision || 'A').trim().toUpperCase()
  if (!/^[A-Z]+$/.test(r)) return r + '.1'
  const c = r.split('')
  for (let i = c.length - 1; i >= 0; i--) { if (c[i] < 'Z') { c[i] = String.fromCharCode(c[i].charCodeAt(0) + 1); return c.join('') } c[i] = 'A' }
  return 'A' + c.join('')
})
function openRevisionDialog () {
  revisionError.value = ''
  revisionTitle.value = form.title || ''
  revisionReason.value = ''
  revisionContentIds.value = packageContents.value.map(c => c.Id)   // everything selected; the user unticks what to leave out
  revisionFileIds.value = uploadedFiles.value.map(f => f.Id)
  revisionDialog.value = true
}
async function confirmRevision () {
  revisionBusy.value = true; revisionError.value = ''
  try {
    const res = await authApi.post(`/packages/${props.pkg.id}/revision`, {
      title: revisionTitle.value.trim(), reason: revisionReason.value.trim(),
      contentIds: revisionContentIds.value, fileIds: revisionFileIds.value
    })
    const d = res.data?.data || {}
    revisionDialog.value = false
    emit('state-changed', { id: props.pkg.id })
    emit('revision-created', { id: d.Id, name: d.Name })
    transError.value = ''
    revisionDone.value = `Revision ${d.Revision} created as ${d.Name} (${d.copiedContents} content(s), ${d.copiedFiles} file(s) copied${d.skippedFiles ? `, ${d.skippedFiles} skipped` : ''}). It is now In Work.`
    await loadData()
  } catch (e) {
    revisionError.value = e.response?.data?.error || e.response?.data?.message || e.message
  } finally { revisionBusy.value = false }
}
const revisionDone = ref('')

// In Approval -> Released without a route: sysadmin only, comment required (also enforced by the backend)
const releaseDialog = ref(false)
const releaseComment = ref('')
const releaseCommentValid = computed(() => releaseComment.value.trim().length >= OBSOLETE_REASON_MIN)
function onPromoteClick () {
  if (currentState.value === 'In Approval' && promoteTarget.value === 'Released') {
    releaseComment.value = ''; transError.value = ''; releaseDialog.value = true
  } else {
    doTransition(promoteTarget.value)
  }
}
async function confirmDirectRelease () {
  if (!releaseCommentValid.value) return
  const ok = await doTransition('Released', releaseComment.value.trim())
  if (ok) releaseDialog.value = false
}

// ── Ownership check: admin/sysadmin OR package creator ──
const currentUserId = computed(() => {
  try {
    const token = localStorage.getItem('authToken')
    if (!token) return null
    return JSON.parse(atob(token.split('.')[1])).sub
  } catch { return null }
})
const currentUserRole = computed(() => localStorage.getItem('userRole') || 'viewer')
const isAdminOrSysadmin = computed(() => currentUserRole.value === 'admin' || currentUserRole.value === 'sysadmin')
const isPackageOwner = computed(() => {
  const createdBy = props.pkg?.createdBy || props.pkg?.CreatedBy
  return createdBy && currentUserId.value && createdBy === currentUserId.value
})
// The DDP assignee (user, or a member of the assignee user group) works on the DDP in Draft / In Work only.
// What they may do is set per action by a sysadmin in the RBAC screen (assignee.* keys).
const WORK_STATES = ['Draft', 'In Work']
const assigneeInfo = ref(null)
const isAssignee = computed(() => !!assigneeInfo.value?.isAssignee && WORK_STATES.includes(currentState.value))
const hasWriteAccess = computed(() => isAdminOrSysadmin.value || isPackageOwner.value || currentUserRole.value === 'leader' ||
  (isAssignee.value && (canAssignee('assignee.edit') || canAssignee('assignee.contents') || canAssignee('assignee.upload') ||
    canAssignee('assignee.promote') || canAssignee('assignee.demote'))))

// 3DX access: disabled when user logged in without 3DX credentials (securityContext = 'local-only')
const has3DXAccess = computed(() => {
  // 3DX auth is on demand per search; per-server access errors are shown on search
  return true
})

const canCreateRoute = computed(() => hasWriteAccess.value && !['Released', 'Exchange', 'Obsolete'].includes(currentState.value) && can('route.create'))
const canEditProperties = computed(() => {
  if (!hasWriteAccess.value) return false
  if (isAssignee.value && canAssignee('assignee.edit') && !can('package.edit')) return true
  if (can('package.edit.any')) return !['Obsolete'].includes(currentState.value)
  if (can('package.edit')) return ['Draft', 'In Work'].includes(currentState.value)
  return false
})
const canUploadFiles = computed(() => hasWriteAccess.value && (can('package.upload') || (isAssignee.value && canAssignee('assignee.upload'))))
// Adding / removing package contents (search, add, delete)
const canEditContents = computed(() => hasWriteAccess.value && (can('package.contents') || (isAssignee.value && canAssignee('assignee.contents'))))
const canPromote = computed(() => {
  if (!hasWriteAccess.value) return false
  // In Approval -> Released goes through the approval route; only sysadmin may release directly (with a comment)
  if (currentState.value === 'In Approval') return currentUserRole.value === 'sysadmin'
  if (can('package.demote.released')) return true
  if (can('package.promote') && ['Draft', 'In Work'].includes(currentState.value)) return true
  if (isAssignee.value && canAssignee('assignee.promote')) return true
  return false
})
const canDemote = computed(() => {
  if (!hasWriteAccess.value) return false
  if (can('package.demote.released')) return true
  if (can('package.demote') && currentState.value === 'In Approval') return true
  // The assignee may send an In Work DDP back to Draft
  if (isAssignee.value && canAssignee('assignee.demote') && currentState.value === 'In Work') return true
  return false
})
const canApproveTask = computed(() => hasWriteAccess.value && can('route.approve'))

// Get current user's email from JWT for task matching
const currentUserEmail = computed(() => {
  try {
    const token = localStorage.getItem('authToken')
    if (!token) return ''
    return JSON.parse(atob(token.split('.')[1])).email || localStorage.getItem('email') || ''
  } catch { return localStorage.getItem('email') || '' }
})

// Cache: DL emails → member emails (loaded once per dialog open)
const dlMemberEmails = ref({})

/**
 * Load DL group member emails for all DL approvers in the routes.
 * Maps DL email → array of member emails from UserGroupMembers.
 */
async function loadDLMemberships () {
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get('/groups', { headers: { Authorization: `Bearer ${token}` } })
    const groups = res.data?.data || []
    const map = {}
    for (const g of groups) {
      // Load members for each group
      const mRes = await authApi.get(`/groups/${g.Id}/members`, { headers: { Authorization: `Bearer ${token}` } })
      const members = mRes.data?.data || []
      // Map each DL-type member's email to the group, and also map group name as a DL
      for (const m of members) {
        if (m.MemberType === 'DL') {
          // The DL email itself maps to all User members in this group
          if (!map[m.MemberEmail.toLowerCase()]) map[m.MemberEmail.toLowerCase()] = []
          for (const u of members) {
            if (u.MemberType === 'User' && u.MemberEmail) {
              map[m.MemberEmail.toLowerCase()].push(u.MemberEmail.toLowerCase())
            }
          }
        }
      }
      // Also map all User emails under any DL in this group
      const dlEmails = members.filter(m => m.MemberType === 'DL').map(m => m.MemberEmail.toLowerCase())
      const userEmails = members.filter(m => m.MemberType !== 'DL' && m.MemberEmail).map(m => m.MemberEmail.toLowerCase())
      // All user members of a group can act on tasks assigned to any DL in that group
      for (const dl of dlEmails) {
        if (!map[dl]) map[dl] = []
        for (const ue of userEmails) {
          if (!map[dl].includes(ue)) map[dl].push(ue)
        }
      }
    }
    dlMemberEmails.value = map
  } catch {
    dlMemberEmails.value = {}
  }
}

/**
 * Can the logged-in user approve/reject this specific task?
 * - Admin/SysAdmin: can act on any task
 * - Direct match: user email === task approver email
 * - DL match: task approver is a DL email, and user is a member of that DL group
 */
function canActOnTask (task) {
  if (isAdminOrSysadmin.value) return true
  const userEmail = currentUserEmail.value.toLowerCase()
  const taskEmail = (task.ApproverEmail || '').toLowerCase()
  if (!userEmail || !taskEmail) return false
  // Direct email match
  if (userEmail === taskEmail) return true
  // DL membership match: check if taskEmail is a DL and user is a member
  const dlMembers = dlMemberEmails.value[taskEmail]
  if (dlMembers && dlMembers.includes(userEmail)) return true
  return false
}

/**
 * Can the logged-in user cancel this route?
 * - Admin/SysAdmin: can cancel any route
 * - Route creator (owner): can cancel their own route
 */
function canCancelRoute (route) {
  if (isAdminOrSysadmin.value) return true
  // Check if the logged-in user created this route
  const userName = localStorage.getItem('username') || ''
  const userFullName = (localStorage.getItem('username') || '').trim()
  const createdByName = (route.CreatedByName || '').trim()
  // Also check by CreatedBy UUID if available
  if (route.CreatedBy && currentUserId.value && route.CreatedBy === currentUserId.value) return true
  // Fallback: match by name
  if (createdByName && (createdByName === userFullName || createdByName.includes(userName))) return true
  return false
}

function stateIndex (s) { return allStates.indexOf(s) }
function normalizeState (s) {
  const l = (s || '').toLowerCase()
  if (l.includes('draft')) return 'Draft'
  if (l.includes('work')) return 'In Work'
  if (l.includes('approval') || l.includes('review')) return 'In Approval'
  if (l === 'exchange') return 'Exchange'
  if (l.includes('released') || l.includes('ready')) return 'Released'
  if (l.includes('obsolete') || l.includes('sent')) return 'Obsolete'
  return s || 'Draft'
}

// ── Load data ────────────────────────────────────────────────────────
// Properties is always open. The other frames start collapsed each time the dialog opens; a click on a header opens or closes that frame
const FRAME_KEYS = ['assignee', 'workflow', 'contents', 'attachments', 'approvals', 'history']
const openFrames = reactive(Object.fromEntries(FRAME_KEYS.map(k => [k, false])))
function toggleFrame (key) { openFrames[key] = !openFrames[key] }
watch(() => props.dialog, (open) => { if (open) FRAME_KEYS.forEach(k => { openFrames[k] = false }) })

watch(() => props.dialog, async (open) => {
  if (open && props.pkg?.id) {
    activeTab.value = 'properties'
    editMode.value = false
    routeError.value = ''
    routeSuccess.value = ''
    populateForm()
    await loadData()
    // Load DL group memberships for approval task access control
    loadDLMemberships()
    // "Revise" was pressed on the list row: open the revision dialog right away
    if (props.openRevision && canCreateRevision.value) openRevisionDialog()
  }
})

// Live updates while the dialog is open (NAF check-in, approvals, other users' edits).
// Skipped while the user is editing properties so their unsaved input isn't overwritten.
onLiveChange(['packages', 'approvals'], () => {
  if (props.dialog && props.pkg?.id && !editMode.value) loadData()
})

// Re-read the package from the DB so state, dates and properties match the server
// (e.g. a rejected approval task demotes the package, so the workflow and buttons must follow).
async function refreshPackage () {
  const id = props.pkg?.id
  if (!id) return
  try {
    const res = await authApi.get(`/packages/${id}`)
    const p = res.data?.data
    if (!p) return
    const fmt = d => { try { return d ? new Date(d).toLocaleString('en-US', { year:'numeric', month:'short', day:'numeric', hour:'numeric', minute:'2-digit', hour12:true }) : '-' } catch { return d } }
    form.status = normalizeState(p.Status || form.status)
    form.title = p.Title || form.title
    form.description = p.Description || ''
    form.revision = p.Revision || form.revision
    form.owner = p.OwnerFullName || p.Owner || form.owner
    form.receivingOrg = p.ReceivingOrg || ''
    form.consumingApp = (p.ConsumingApp || '').split(',').map(s => s.trim()).filter(Boolean)
    form.packageLevel = p.PackageLevel || ''
    form.targetFormats = (p.TargetFormats || '').split(',').map(s => s.trim()).filter(Boolean)
    form.filterByOrg = p.FilterByOrg || ''
    form.modifiedDate = fmt(p.UpdatedAt)
  } catch { /* keep current values */ }
}

async function loadData () {
  const id = props.pkg?.id
  if (!id) return
  loadingHistory.value = true
  try {
    await refreshPackage()
    await loadAssignee()
    const [histRes, transRes, filesRes, wfRes, apprRes, contRes] = await Promise.allSettled([
      authApi.get(`/packages/${id}/history`),
      authApi.get(`/packages/${id}/transitions`),
      authApi.get(`/files/${id}`),
      authApi.get(`/packages/${id}/workflow`),
      authApi.get(`/approvals/${id}`),
      authApi.get(`/packages/${id}/contents`)
    ])
    workflowHistory.value = histRes.status === 'fulfilled' ? (histRes.value.data?.data || []) : []
    validTransitions.value = transRes.status === 'fulfilled' ? (transRes.value.data?.data?.transitions || transRes.value.data?.transitions || []) : []
    uploadedFiles.value = filesRes.status === 'fulfilled' ? (filesRes.value.data?.data || []) : []
    workflowTransitions.value = wfRes.status === 'fulfilled' ? (wfRes.value.data?.data || []) : []
    approvalRoutes.value = apprRes.status === 'fulfilled' ? (apprRes.value.data?.data || []) : []
    packageContents.value = contRes.status === 'fulfilled' ? (contRes.value.data?.data || []) : []
  } catch { /* ignore */ }
  finally { loadingHistory.value = false }
}

// ── Assignee: set / change by the owner or an admin, work done by the assignee ──
const assigneeError = ref('')
const assigneeDialog = ref(false)
const assigneeDialogError = ref('')
const assigneeWarnings = ref([])
const assigneeSaving = ref(false)
const assigneeUsers = ref([])
const assigneeGroups = ref([])
const assigneeForm = reactive({ userId: null, groupId: null, instructions: '' })
const assigneeFormValid = computed(() => {
  const has = !!assigneeForm.userId || !!assigneeForm.groupId
  return has ? (assigneeForm.instructions || '').trim().length >= 10 : !!assigneeInfo.value?.hasAssignee
})
const doneDialog = ref(false)
const doneComments = ref('')
const doneError = ref('')
const doneSaving = ref(false)

async function loadAssignee () {
  const id = props.pkg?.id
  if (!id) return
  try {
    const res = await authApi.get(`/packages/${id}/assignee`)
    assigneeInfo.value = res.data?.data || null
  } catch { assigneeInfo.value = null }
}

async function openAssigneeDialog () {
  assigneeDialogError.value = ''; assigneeWarnings.value = []
  try {
    const res = await authApi.get('/packages/assignee-candidates')
    const d = res.data?.data || {}
    assigneeUsers.value = (d.users || []).map(u => ({ id: u.id, label: `${u.name || u.username} (${u.username})` }))
    assigneeGroups.value = (d.groups || []).map(g => ({ id: g.id, label: `${g.name} (${g.memberCount} members)` }))
  } catch { assigneeUsers.value = []; assigneeGroups.value = [] }
  assigneeForm.userId = assigneeInfo.value?.assigneeUserId || null
  assigneeForm.groupId = assigneeInfo.value?.assigneeGroupId || null
  assigneeForm.instructions = assigneeInfo.value?.instructions || ''
  assigneeDialog.value = true
}

async function saveAssignee () {
  assigneeSaving.value = true; assigneeDialogError.value = ''; assigneeWarnings.value = []
  try {
    const res = await authApi.put(`/packages/${props.pkg.id}/assignee`, {
      userId: assigneeForm.userId || '', groupId: assigneeForm.groupId || '', instructions: (assigneeForm.instructions || '').trim()
    })
    const d = res.data?.data || {}
    assigneeInfo.value = d
    assigneeWarnings.value = d.warnings || []
    if (!assigneeWarnings.value.length) assigneeDialog.value = false
    emit('state-changed', { id: props.pkg.id })
    await loadData()
  } catch (e) {
    assigneeDialogError.value = e.response?.data?.error || e.message
  } finally { assigneeSaving.value = false }
}

function openDoneDialog () {
  doneComments.value = ''; doneError.value = ''; doneDialog.value = true
}

async function saveDone () {
  doneSaving.value = true; doneError.value = ''
  try {
    const res = await authApi.post(`/packages/${props.pkg.id}/assignee/done`, { comments: doneComments.value.trim() })
    assigneeInfo.value = res.data?.data || assigneeInfo.value
    doneDialog.value = false
    await loadData()
  } catch (e) {
    doneError.value = e.response?.data?.error || e.message
  } finally { doneSaving.value = false }
}
// ── Save properties ──────────────────────────────────────────────────
async function saveProperties () {
  const { valid } = await propsForm.value.validate()
  if (!valid) return
  saving.value = true
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/packages/${props.pkg.id}`, {
      title: form.title,
      description: form.description,
      disclaimer: form.disclaimer || '',
      receivingOrg: form.receivingOrg,
      consumingApp: Array.isArray(form.consumingApp) ? form.consumingApp.join(',') : form.consumingApp,
      filterByOrg: form.filterByOrg,
      packageLevel: form.packageLevel,
      targetFormats: Array.isArray(form.targetFormats) ? form.targetFormats.join(',') : form.targetFormats,
      revision: form.revision
    }, { headers: { Authorization: `Bearer ${token}` } })
    editMode.value = false
    emit('state-changed', { id: props.pkg.id })
    await loadData()
  } catch (e) {
    transError.value = e.response?.data?.error || e.message
  } finally { saving.value = false }
}

function cancelEdit () {
  populateForm()
  editMode.value = false
}

// ── Workflow transition ──────────────────────────────────────────────
async function doTransition (toState, comments) {
  transitioning.value = true
  transError.value = ''
  try {
    const token = localStorage.getItem('authToken')
    const body = comments ? { toState, comments } : { toState }
    await authApi.post(`/packages/${props.pkg.id}/transition`, body, { headers: { Authorization: `Bearer ${token}` } })
    form.status = toState
    emit('state-changed', { id: props.pkg.id, newState: toState })
    await loadData()
    return true
  } catch (e) {
    transError.value = e.response?.data?.error || e.response?.data?.message || e.message
    return false
  } finally { transitioning.value = false }
}

// ── File upload ──────────────────────────────────────────────────────
function triggerFileInput () { fileInputEl.value?.click() }
function onDrop (e) { isDragging.value = false; const f = e.dataTransfer?.files; if (f?.length) uploadFiles(f) }
function onFileSelect (e) { const f = e.target?.files; if (f?.length) uploadFiles(f); e.target.value = '' }

async function uploadFiles (fileList) {
  const id = props.pkg?.id; if (!id) return
  uploading.value = true; uploadProgress.value = 0
  try {
    const token = localStorage.getItem('authToken')
    const fd = new FormData()
    for (let i = 0; i < fileList.length; i++) fd.append('files', fileList[i])
    const { AUTH_BASE } = await import('../composables/useAuthApi.js')
    const axios = (await import('axios')).default
    await axios.post(`${AUTH_BASE}/files/${id}/upload`, fd, {
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
      timeout: 0,
      onUploadProgress (e) { if (e.total) uploadProgress.value = Math.round((e.loaded / e.total) * 100) }
    })
    await loadData()
  } catch (e) { transError.value = 'Upload failed: ' + (e.response?.data?.error || e.message) }
  finally { uploading.value = false; uploadProgress.value = 0 }
}

async function downloadFile (fileId, fileName) {
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get(`/files/download/${fileId}`, {
      responseType: 'blob',
      headers: { Authorization: `Bearer ${token}` }
    })
    const url = window.URL.createObjectURL(new Blob([res.data]))
    const a = document.createElement('a')
    a.href = url; a.download = fileName; a.style.display = 'none'
    document.body.appendChild(a); a.click(); document.body.removeChild(a)
    window.URL.revokeObjectURL(url)
  } catch (e) { console.error('Download failed:', e.message) }
}

async function removeFile (fileId) {
  try {
    const token = localStorage.getItem('authToken')
    await authApi.delete(`/files/${fileId}`, { headers: { Authorization: `Bearer ${token}` } })
    await loadData()
  } catch (e) { console.error('Remove failed:', e.message) }
}

// ── Package Contents (search 3DX + add to DB) ───────────────────────
async function search3DXParts (targetServer, creds) {
  if (!contentSearch.value?.trim()) return
  searchingParts.value = true
  searchResults.value = []
  try {
    const query = contentSearch.value.trim()
    var queryParamsVal = {}
    
    // Append org filter if Filter Parts by Org is not Boeing
    const filterOrg = (form.filterByOrg || '').trim()
    let searchStr = query
    if (filterOrg && filterOrg.toLowerCase() !== 'boeing') {
      searchStr = '(' + query + ') AND ((([ds6w:organizationResponsible]:\'' + filterOrg + '\')))'
    }

    // Select 3DX API path based on part type
    let apiPath = '/resources/v1/modeler/dseng/dseng:EngItem/search'
    queryParamsVal = { '$searchStr': searchStr, '$mask': 'dskern:Mask.Default', '$top': '1000' }
    if (searchPartType.value === 'EBOM') {
      apiPath = '/resources/v1/modeler/dseng/dseng:EngItem/search'
      queryParamsVal = { '$searchStr': searchStr, '$mask': 'dskern:Mask.Default', '$top': '1000' }
    } else if (searchPartType.value === 'MBOM') {
      apiPath = '/resources/v1/modeler/dsmfg/dsmfg:MfgItem/search'
      queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsmfg:MfgItemMask.Default', '$top': '1000' }
    } else if (searchPartType.value === 'MBOM-WP') {
      apiPath = '/resources/v1/modeler/dsprcs/dsprcs:MfgProcess/search'
      queryParamsVal = { '$searchStr': searchStr, '$mask': 'dsprcs:MfgProcessMask.Default', '$top': '1000' }
    }

    // Search on the PLM env linked to the package: backend does a fresh 3DX auth
    // for the logged-in user on that server, runs the search, then logs out.
    const server = (typeof targetServer === 'string' && targetServer) ? targetServer : (pkgSources.value[0]?.server || '')
    if (!server) {
      transError.value = 'No PLM environment linked to this package.'
      return { ok: false, stage: 'validate', message: transError.value }
    }
    // The user's own 3DX credentials go in this one request body only; they are never kept in the page state
    const res = await authApi.post('/plm/search', {
      serverName: server, path: apiPath, queryParams: queryParamsVal,
      ...(creds ? { username: creds.username, password: creds.password } : {})
    })
    selectedServerName.value = server

    const raw = res.data?.member || res.data?.data || res.data?.results || (Array.isArray(res.data) ? res.data : [])
    searchResults.value = raw.map(m => {
      const attrs = m.dataelements || m.attributes || {}
      const id = m.id || m.physicalid || attrs.physicalid || m.physicalId || attrs.physicalId || ''
      const name = m.name || attrs.name || attrs.Name || ''
      const title = attrs['V_Name'] || attrs.title || m.title || m.Title || m['attribute[PLMEntity.V_Name]'] || name
      return {
        id,
        physicalId: id,
        title,
        type: m.type || attrs.type || 'VPMReference',
        name,
        revision: m.revision || attrs.revision || attrs.Revision || '',
        owner: m.owner || attrs.owner || attrs.Owner || '',
        description: attrs['V_description'] || attrs.description || m.description || '',
        organization: m.organization || attrs.organization || '',
        collabspace: m.collabspace || attrs.collabspace || '',
        plmEnv: server ? `3DX PLM (${server})` : '3DX PLM',
        state: m.state || m.stateDisplay || attrs.state || attrs['current'] || ''
      }
    })

    if (searchResults.value.length === 0) {
      transError.value = 'No parts found matching "' + query + '"'
    }
    return { ok: true }
  } catch (e) {
    // stage comes from the backend: validate (server down), authenticate (no account), search (API failed)
    const message = e.response?.data?.error || e.message
    transError.value = message
    return { ok: false, stage: e.response ? (e.response.data?.stage || 'search') : 'validate', message }
  } finally {
    searchingParts.value = false
  }
}

async function addContentFromSearch (item) {
  const id = props.pkg?.id
  if (!id) { transError.value = 'Package ID not found'; return }
  try {
    const token = localStorage.getItem('authToken')
    if (!token) { transError.value = 'Auth token missing. Please re-login.'; return }
    // Auto-detect model type
    const name = (item.name || '').toLowerCase()
    let modelType = item._autoModelType || null
    if (!modelType) {
      if (name.includes('prd-') || name.includes('mass-')) modelType = 'CADModel'
    }
    // Get source URL from login session
    const spaceUrl = localStorage.getItem('spaceUrl') || ''
    const sourceURL = item._source === 'cameo' ? (item.sourceURL || selectedServerName.value || 'Cameo/MagicDraw') : (selectedServerName.value || spaceUrl)

    await authApi.post(`/packages/${id}/contents`, {
      items: [{
        contentType: item.type || 'VPMReference',
        name: item.name || item.title || 'Unknown',
        title: item.title || item.name || '',
        revision: item.revision || '',
        plmEnv: item.plmEnv || ['3DX PLM','MBSE/CAMEO'],
        exportImport: 'N/A',
        maturity: item.state || '',
        owner: item.owner || '',
        physicalId: item.physicalId || item.id || '',
        description: item.description || '',
        organization: item.organization || '',
        collabspace: item.collabspace || '',
        modelType,
        sourceURL,
        plmServerName: selectedServerName.value
      }]
    }, { headers: { Authorization: `Bearer ${token}` } })

    // Remove from search results
    searchResults.value = searchResults.value.filter(r => r.id !== item.id)
    // Reload contents
    await loadData()
  } catch (e) {
    transError.value = 'Add failed: ' + (e.response?.data?.error || e.message)
  }
}

function toggleManualAdd () {
  showManualAdd.value = !showManualAdd.value
  if (showManualAdd.value) {
    // Set defaults based on 3DX access
    manualRow.contentType = has3DXAccess.value ? 'VPMReference' : 'MBSE / CAMEO'
    manualRow.plmEnv = has3DXAccess.value ? '3DX PLM' : 'MBSE'
  }
}

async function saveManualRow () {
  if (!manualRow.name?.trim()) return
  const id = props.pkg?.id
  if (!id) { transError.value = 'Package ID not found'; return }
  try {
    const token = localStorage.getItem('authToken')
    await authApi.post(`/packages/${id}/contents`, {
      items: [{
        contentType: manualRow.contentType || 'VPMReference',
        name: manualRow.name.trim(),
        title: manualRow.title || manualRow.name.trim(),
        revision: manualRow.revision || 'A',
        plmEnv: manualRow.plmEnv || '3DX PLM',
        exportImport: manualRow.exportImport || 'N/A',
        maturity: manualRow.maturity || '',
        owner: manualRow.owner || '',
        physicalId: manualRow.physicalId || '',
        description: '',
        sourceURL: manualRow.sourceURL || ''
      }]
    }, { headers: { Authorization: `Bearer ${token}` } })
    // Reset form
    Object.assign(manualRow, { name: '', title: '', contentType: has3DXAccess.value ? 'VPMReference' : 'MBSE / CAMEO', revision: 'A', owner: '', physicalId: '', plmEnv: has3DXAccess.value ? '3DX PLM' : 'MBSE', maturity: '', exportImport: 'N/A', sourceURL: '' })
    showManualAdd.value = false
    await loadData()
  } catch (e) {
    transError.value = 'Add failed: ' + (e.response?.data?.error || e.message)
  }
}

async function removeContent (contentId) {
  try {
    const token = localStorage.getItem('authToken')
    await authApi.delete(`/packages/contents/${contentId}`, { headers: { Authorization: `Bearer ${token}` } })
    await loadData()
  } catch (e) {
    transError.value = 'Remove failed: ' + (e.response?.data?.error || e.message)
  }
}

// ── MBSE / Cameo search ──────────────────────────────────────────────
async function searchMBSECameo (targetServer, creds) {
  if (!contentSearch.value?.trim()) return { ok: false, stage: 'validate', message: 'Enter a search text.' }
  searchingMBSE.value = true
  searchResults.value = []
  try {
    const query = contentSearch.value.trim()
    // Search the MBSE / Cameo environment linked to the package (selected on package creation)
    const server = (typeof targetServer === 'string' && targetServer)
      ? targetServer
      : (pkgSources.value.find(s => isCameo(s) && s.server)?.server || '')
    if (!server) {
      transError.value = 'No MBSE / Cameo environment linked to this package.'
      return { ok: false, stage: 'validate', message: transError.value }
    }

    // The user's own MBSE credentials go in this one request body only; they are never kept in the page state
    const res = await authApi.post('/plm/mbse-search', {
      serverName: server, query,
      ...(creds ? { username: creds.username, password: creds.password } : {})
    })

    const members = res.data?.data || []
    searchResults.value = members.map(m => {
      const attrs = {}
      const name = (m.name || '').toLowerCase()
      // Auto-detect model type
      let autoModelType = 'ArchitectureModel'
      if (name.includes('prd-') || name.includes('mass-') || name.includes('cad')) {
        autoModelType = 'CADModel'
      } else if (name.includes('req') || name.includes('requirement')) {
        autoModelType = 'RequirementModel'
      } else if (name.includes('behav') || name.includes('state') || name.includes('activity')) {
        autoModelType = 'BehavioralModel'
      }
      return {
        id: m.id || m.physicalid || attrs.physicalid || '',
        title: attrs['V_Name'] || attrs.title || m.title || m.Title || '',
        type: m.type || attrs.type || 'MBSE Model',
        name: m.name || attrs.name || '',
        revision: m.revision || attrs.revision || '',
        owner: m.owner || attrs.owner || '',
        description: attrs['V_description'] || attrs.description || m.description || '',
        collabspace: m.collabspace || m.organization || attrs.collabspace || '',
        state: m.state || m.stateDisplay || attrs.state || '',
        plmEnv: `MBSE (${server})`,
        sourceURL: m.url || '',
        _source: 'cameo',
        _autoModelType: autoModelType
      }
    })

    if (searchResults.value.length === 0) {
      transError.value = 'No MBSE/Cameo models found matching "' + query + '"'
    }
    return { ok: true }
  } catch (e) {
    const message = e.response?.data?.error || e.message
    transError.value = message
    return { ok: false, stage: e.response ? (e.response.data?.stage || 'search') : 'validate', message }
  } finally {
    searchingMBSE.value = false
  }
}

// ── Model Type update ────────────────────────────────────────────────
async function onModelTypeChange (item, modelType) {
  // Update locally first so UI reacts immediately
  item.ModelType = modelType
  // Then persist to DB
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/packages/contents/${item.Id}/model-type`,
      { modelType },
      { headers: { Authorization: `Bearer ${token}` } }
    )
  } catch (e) {
    transError.value = 'Failed to update model type: ' + (e.response?.data?.error || e.message)
  }
}

// ── Consuming App update ─────────────────────────────────────────────
async function onConsumingAppChange (item, consumingApp) {
  item.ConsumingApp = consumingApp
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/packages/contents/${item.Id}/consuming-app`,
      { consumingApp },
      { headers: { Authorization: `Bearer ${token}` } }
    )
  } catch (e) {
    transError.value = 'Failed to update consuming app: ' + (e.response?.data?.error || e.message)
  }
}

// ── Model Manifest helpers ───────────────────────────────────────────
function manifestBtnLabel (item) {
  const name = (item.Name || '').toLowerCase()
  if (name.includes('prd-') || name.includes('mass-')) return 'CAD Manifest'
  if (item.ModelType === 'CADModel') return 'CAD Manifest'
  if (item.ModelType === 'ArchitectureModel') return 'Architecture Manifest'
  if (item.ModelType === 'RequirementModel') return 'Requirement Manifest'
  if (item.ModelType === 'BehavioralModel') return 'Behavioral Manifest'
  return 'Generate Manifest'
}

function manifestBtnColor (modelType) {
  const map = { CADModel: 'blue', ArchitectureModel: 'deep-purple', RequirementModel: 'teal', BehavioralModel: 'orange' }
  return map[modelType] || 'primary'
}

function manifestBtnIcon (modelType) {
  const map = { CADModel: 'mdi-cube-outline', ArchitectureModel: 'mdi-sitemap', RequirementModel: 'mdi-clipboard-text', BehavioralModel: 'mdi-state-machine' }
  return map[modelType] || 'mdi-file-document-outline'
}

async function generateManifest (item) {
  const manifestType = manifestBtnLabel(item)
  transError.value = ''

  // Validate: Consuming App must be selected
  if (!item.ConsumingApp) {
    transError.value = `Please select a Consuming Application from the drop-down for "${item.Name}" before generating the manifest.`
    return
  }

  try {
    const token = localStorage.getItem('authToken')
    const pkgId = props.pkg?.id || props.pkg?.Id
    const res = await authApi.post(`/packages/${pkgId}/generate-manifest`, {
      contentId: item.Id,
      modelType: item.ModelType,
      // Package details
      packageName: form.name,
      packageTitle: form.title,
      receivingOrg: form.receivingOrg,
      filterByOrg: form.filterByOrg,
      targetFormats: Array.isArray(form.targetFormats) ? form.targetFormats.join(',') : form.targetFormats,
      // Part details
      contentType: item.ContentType,
      partName: item.Name,
      partTitle: item.Title,
      revision: item.Revision,
      owner: item.Owner,
      physicalId: item.PhysicalId,
      maturity: item.Maturity,
      plmEnv: item.PLMEnv,
      consumingApp: item.ConsumingApp || '',
      // 3DX session (for matrix.db.Context if available)
      sessionKey: localStorage.getItem('sessionId') || '',
      securityContext: localStorage.getItem('securityContext') || '',
      spaceUrl: localStorage.getItem('spaceUrl') || '',
      passportUrl: localStorage.getItem('passportUrl') || ''
    }, { headers: { Authorization: `Bearer ${token}` } })

    const data = res.data?.data
    if (data?.message) {
      transError.value = ''
      await showAlert(data.message, { title: 'Package', type: 'success' })
      await loadData()
    }
  } catch (e) {
    const msg = e.response?.data?.message || e.response?.data?.error || e.response?.data?.detail || e.message
    transError.value = `Manifest generation failed: ${msg}`
  }
}

// ── Approvals ────────────────────────────────────────────────────────
async function createRoute () {
  routeError.value = ''
  routeSuccess.value = ''

  // Validate
  if (!newRoute.title?.trim()) {
    routeError.value = 'Route Title is required'
    return
  }
  const validApprovers = newRoute.approvers.filter(a => a.name?.trim() && a.email?.trim())
  if (validApprovers.length === 0) {
    routeError.value = 'At least one approver with Name and Email is required. Use "Load Members" to add from a group or enter manually.'
    return
  }

  // Check permission
  if (!canCreateRoute.value) {
    routeError.value = 'You do not have permission to create approval routes. Only the package owner, Admin, or users with "route.create" permission can create routes.'
    return
  }

  creatingRoute.value = true
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.post(`/approvals/${props.pkg.id}`, {
      routeTitle: newRoute.title,
      instructions: newRoute.instructions,
      dueDate: newRoute.dueDate || null,
      approvers: validApprovers,
      approvalMode: newRoute.approvalMode || 'Any'
    }, { headers: { Authorization: `Bearer ${token}` } })

    routeSuccess.value = `Route created (${newRoute.approvalMode} mode) with ${validApprovers.length} approver(s). Approval emails sent!`
    showCreateRoute.value = false
    Object.assign(newRoute, { title: '', dueDate: '', instructions: '', approvalMode: 'Any', approvers: [{ name: '', email: '' }] })
    selectedApprovalGroup.value = null
    await loadData()
    emit('state-changed', { id: props.pkg.id })
  } catch (e) {
    const errMsg = e.response?.data?.error || e.message
    if (e.response?.status === 403) {
      routeError.value = `Permission denied: ${errMsg}. You need "route.create" permission or be the package owner to create approval routes.`
    } else if (e.response?.status === 401) {
      routeError.value = 'Your session has expired. Please log in again.'
    } else {
      routeError.value = `Failed to create route: ${errMsg}`
    }
  } finally {
    creatingRoute.value = false
  }
}

async function openCreateRoute () {
  routeError.value = ''
  routeSuccess.value = ''
  approverSearch.value = ''
  approverSearchResults.value = []
  const pkgName = props.pkg?.name || 'this'
  newRoute.instructions = `Please review the ${pkgName} package and provide your review comments with either approval or rejection on it.`
  selectedApprovalGroup.value = null
  // Load approval groups
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get('/groups/type/Approval', { headers: { Authorization: `Bearer ${token}` } })
    approvalGroups.value = (res.data?.data || []).map(g => ({ ...g, label: `${g.Name} (${g.MemberCount} members)` }))
  } catch { approvalGroups.value = [] }
  showCreateRoute.value = true
}

// Search users to add as approvers
async function searchApprovers () {
  if (!approverSearch.value?.trim()) return
  searchingApprovers.value = true
  try {
    const res = await authApi.get('/users/search', { params: { q: approverSearch.value } })
    approverSearchResults.value = (res.data?.data || []).filter(u =>
      !newRoute.approvers.some(a => a.email === u.Email)
    )
  } catch { approverSearchResults.value = [] }
  finally { searchingApprovers.value = false }
}

// Add a user from search results to the approvers list
function addApproverFromSearch (u) {
  const name = `${u.FirstName || ''} ${u.LastName || ''}`.trim() || u.Username
  const email = u.Email
  if (newRoute.approvers.some(a => a.email === email)) return
  // Replace empty row or add new
  const emptyIdx = newRoute.approvers.findIndex(a => !a.name?.trim() && !a.email?.trim())
  if (emptyIdx >= 0) {
    newRoute.approvers[emptyIdx] = { name, email }
  } else {
    newRoute.approvers.push({ name, email })
  }
  approverSearchResults.value = approverSearchResults.value.filter(r => r.Email !== email)
}

async function loadGroupApprovers () {
  if (!selectedApprovalGroup.value?.Id) return
  loadingGroupMembers.value = true
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get(`/groups/${selectedApprovalGroup.value.Id}/members`, { headers: { Authorization: `Bearer ${token}` } })
    const members = res.data?.data || []
    // Add group members to approvers (avoid duplicates)
    for (const m of members) {
      if (!newRoute.approvers.some(a => a.email === m.MemberEmail)) {
        newRoute.approvers.push({ name: m.MemberName, email: m.MemberEmail })
      }
    }
    // Remove empty rows
    newRoute.approvers = newRoute.approvers.filter(a => a.name || a.email)
    if (newRoute.approvers.length === 0) newRoute.approvers.push({ name: '', email: '' })
  } catch {
    transError.value = 'Failed to load group members'
  } finally {
    loadingGroupMembers.value = false
  }
}

function openActionDialog (id, type) {
  const config = {
    Approved: { title: 'Approve Task', label: 'Approval comments *', color: 'success', icon: 'mdi-check-decagram' },
    Rejected: { title: 'Reject Task', label: 'Reason for rejection *', color: 'error', icon: 'mdi-close-octagon' },
    Cancel:   { title: 'Cancel Route', label: 'Reason for cancellation *', color: 'warning', icon: 'mdi-cancel' }
  }
  const c = config[type] || config.Rejected
  Object.assign(actionDialog, { show: true, id, type, comments: '', ...c })
}

async function confirmAction () {
  if (!actionDialog.comments?.trim()) return
  if (actionDialog.type === 'Cancel') {
    await cancelRoute(actionDialog.id, actionDialog.comments)
  } else {
    await respondTask(actionDialog.id, actionDialog.type, actionDialog.comments)
  }
  actionDialog.show = false
}

async function respondTask (taskId, action, comments) {
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/approvals/tasks/${taskId}`, { action, comments }, { headers: { Authorization: `Bearer ${token}` } })
    await loadData()
    emit('state-changed', { id: props.pkg.id })
  } catch (e) { transError.value = e.response?.data?.error || e.message }
}

async function cancelRoute (routeId, comments) {
  try {
    const token = localStorage.getItem('authToken')
    await authApi.put(`/approvals/${routeId}/cancel`, { comments }, { headers: { Authorization: `Bearer ${token}` } })
    await loadData()
    emit('state-changed', { id: props.pkg.id })
  } catch (e) { transError.value = e.response?.data?.error || e.message }
}

function taskIcon (status) {
  return { Pending: 'mdi-clock-outline', Approved: 'mdi-check-circle', Rejected: 'mdi-close-circle', Cancelled: 'mdi-cancel' }[status] || 'mdi-circle'
}
function taskIconColor (status) {
  return { Pending: 'warning', Approved: 'success', Rejected: 'error', Cancelled: 'grey' }[status] || 'grey'
}

// ── MBSE Graph Popup ─────────────────────────────────────────────────
const mbseGraphDialog = ref(false)
const mbseGraphLoading = ref(null)
const mbseLayoutMode = ref('grid') // file ID being loaded or true
const mbseGraphFileName = ref('')
const mbseGraphData = ref({ nodes: [], edges: [], domains: [], relationTypes: [] })
const mbseGraphDomains = computed(() => mbseGraphData.value.domains || [])
const mbseGraphRelTypes = computed(() => mbseGraphData.value.relationTypes || [])
const mbseSearch = ref('')
const mbseHiddenDomains = ref(new Set())
const mbseSelectedNode = ref(null)
const mbseSvgEl = ref(null)
let mbseZoomRef = null
let mbseSvgRef = null
let mbseGRootRef = null
let mbseSim = null

const MBSE_DOMAIN_COLORS = { Requirement: '#e74c3c', SystemRequirement: '#e74c3c', Function: '#9b59b6', SystemComponent: '#2ecc71', ComponentInterface: '#f39c12', MechanicalComponent: '#3498db' }
const MBSE_EDGE_COLORS = { satisfy: '#f39c12', allocate: '#2ecc71', refine: '#3498db', deriveReqt: '#9b59b6', verify: '#e74c3c', partOf: '#7f8c8d' }
const MBSE_DOMAIN_COLS = { Requirement: 0, SystemRequirement: 1, Function: 2, SystemComponent: 3, ComponentInterface: 4, MechanicalComponent: 5 }

function mbseDomainColor (d) { return MBSE_DOMAIN_COLORS[d] || '#888' }
function mbseEdgeColor (t) { return MBSE_EDGE_COLORS[t] || '#7f8c8d' }
function isMdzipFile (name) { return name && name.toLowerCase().endsWith('.mdzip') }
function isCadFile (name) { if (!name) return false; const ext = name.toLowerCase(); return ext.endsWith('.step') || ext.endsWith('.stp') || ext.endsWith('.3dxml') }

// ── 3D Viewer Popup ──────────────────────────────────────────────────
const viewer3dDialog = ref(false)
const viewer3dLoading = ref(null)
const viewer3dFileName = ref('')
const viewer3dContainer = ref(null)
const productInfo3d = ref(null)
const wireframe = ref(false)
let threeRenderer = null
let threeScene = null
let threeCamera = null
let threeControls = null
let threeAnimId = null

// CAD viewer: STEP / STP only (3DXML is binary UVR and cannot be rendered)
function is3DFile (name) {
  if (!name) return false
  const ext = name.toLowerCase()
  return ext.endsWith('.step') || ext.endsWith('.stp')
}
function is3dxmlFile (name) { return !!name && name.toLowerCase().endsWith('.3dxml') }

async function open3DViewer (file) {
  if (!is3DFile(file?.FileName)) return
  viewer3dLoading.value = file.Id
  viewer3dFileName.value = file.FileName
  productInfo3d.value = null
  wireframe.value = false
  viewer3dDialog.value = true

  await nextTick()
  setTimeout(async () => {
    try {
      const ext = file.FileName.toLowerCase()
      if (ext.endsWith('.3dxml')) {
        await load3dxmlInfo(file)
      } else {
        await loadStepFile(file)
      }
    } catch (e) {
      console.error('3D viewer error:', e)
      // Fallback: show placeholder scene
      init3DScene()
      addPlaceholderGeometry(file.FileName)
    } finally {
      viewer3dLoading.value = null
    }
  }, 200)
}

async function load3dxmlInfo (file) {
  try {
    const res = await authApi.get(`/files/3dxml-info/${file.Id}`)
    productInfo3d.value = res.data
  } catch (e) {
    console.error('3DXML info failed:', e)
    productInfo3d.value = { Status: 'Could not parse product info' }
  }
  init3DScene()
  addPlaceholderGeometry(file.FileName)
}

async function loadStepFile (file) {
  try {
    await init3DScene()
    const THREE = await import('three')

    // Fetch file bytes from backend
    const { AUTH_BASE } = await import('../composables/useAuthApi.js')
    const token = localStorage.getItem('authToken')
    const axios = (await import('axios')).default
    const res = await axios.get(`${AUTH_BASE}/files/raw/${file.Id}`, {
      headers: { Authorization: `Bearer ${token}` },
      responseType: 'arraybuffer'
    })

    // 1) Server-side OpenCascade conversion to glTF (same path as the CAD Viewer page)
    try {
      const fd = new FormData()
      fd.append('file', new Blob([res.data], { type: 'application/octet-stream' }), file.FileName)
      const conv = await axios.post(`${AUTH_BASE}/files/convert-cad`, fd, {
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'multipart/form-data' },
        responseType: 'arraybuffer', timeout: 0, validateStatus: () => true
      })
      const ct = conv.headers['content-type'] || ''
      if (conv.status >= 400 || ct.includes('json') || ct.includes('text/html') || !conv.data || conv.data.byteLength < 100) {
        throw new Error('Server conversion failed (' + conv.status + ')')
      }
      const { GLTFLoader } = await import('three/examples/jsm/loaders/GLTFLoader.js')
      const url = URL.createObjectURL(new Blob([conv.data], { type: 'model/gltf-binary' }))
      const gltf = await new Promise((resolve, reject) => new GLTFLoader().load(url, resolve, undefined, reject))
      URL.revokeObjectURL(url)
      const g = gltf.scene
      g.traverse(child => {
        if (child.isMesh && child.geometry) {
          child.material = new THREE.MeshStandardMaterial({ color: 0xe3edf5, metalness: 0, roughness: 0.9, side: THREE.DoubleSide, wireframe: wireframe.value })
          const edges = new THREE.LineSegments(new THREE.EdgesGeometry(child.geometry, 20), new THREE.LineBasicMaterial({ color: 0x607d8b, transparent: true, opacity: 0.18 }))
          child.add(edges)
        }
      })
      threeScene.add(g)
      fitViewerCamera(THREE, g)
      return
    } catch (serverErr) {
      console.warn('[3D viewer] server conversion failed, trying browser WASM:', serverErr.message)
    }

    // 2) Fallback: parse in the browser with occt-import-js
    const occtModule = await import('occt-import-js')
    const occt = await occtModule.default()
    const result = occt.ReadStepFile(new Uint8Array(res.data), null)

    if (!result.success || !result.meshes || result.meshes.length === 0) {
      throw new Error('No meshes returned')
    }

    const colors = [0x2196F3, 0x4CAF50, 0xFF9800, 0x9C27B0, 0x00BCD4, 0xF44336]
    const group = new THREE.Group()

    result.meshes.forEach((meshData, idx) => {
      if (!meshData.index || !meshData.attributes?.position) return
      const geo = new THREE.BufferGeometry()
      geo.setAttribute('position', new THREE.Float32BufferAttribute(meshData.attributes.position.array, 3))
      if (meshData.attributes.normal) geo.setAttribute('normal', new THREE.Float32BufferAttribute(meshData.attributes.normal.array, 3))
      geo.setIndex(new THREE.BufferAttribute(meshData.index.array, 1))
      if (!meshData.attributes.normal) geo.computeVertexNormals()

      let col = colors[idx % colors.length]
      if (meshData.color) col = new THREE.Color(meshData.color[0] / 255, meshData.color[1] / 255, meshData.color[2] / 255)

      group.add(new THREE.Mesh(geo, new THREE.MeshPhongMaterial({ color: col, side: THREE.DoubleSide, wireframe: wireframe.value })))
      const edges = new THREE.EdgesGeometry(geo, 15)
      group.add(new THREE.LineSegments(edges, new THREE.LineBasicMaterial({ color: 0x222233, transparent: true, opacity: 0.4 })))
    })

    threeScene.add(group)

    fitViewerCamera(THREE, group)

  } catch (e) {
    console.error('STEP/OCCT load failed:', e)
    await init3DScene()
    await addPlaceholderGeometry(file.FileName)
  }
}

function fitViewerCamera (THREE, obj) {
  const box = new THREE.Box3().setFromObject(obj)
  const center = box.getCenter(new THREE.Vector3())
  const size = box.getSize(new THREE.Vector3())
  const dist = Math.max(size.x, size.y, size.z, 0.001) * 1.8
  threeCamera.position.set(center.x + dist * 0.6, center.y + dist * 0.5, center.z + dist * 0.6)
  threeCamera.near = Math.max(dist / 1000, 0.001)
  threeCamera.far = dist * 100
  threeControls.target.copy(center)
  threeCamera.updateProjectionMatrix()
  threeControls.update()
}

async function init3DScene () {
  const container = viewer3dContainer.value
  if (!container) return

  cleanup3D()

  const THREE = await import('three')
  const { OrbitControls } = await import('three/examples/jsm/controls/OrbitControls.js')

  const w = container.clientWidth || 800
  const h = container.clientHeight || 600

  threeScene = new THREE.Scene()
  threeScene.background = new THREE.Color(0xf0f4f8)

  threeCamera = new THREE.PerspectiveCamera(45, w / h, 0.1, 10000)
  threeCamera.position.set(5, 5, 5)
  threeCamera.lookAt(0, 0, 0)

  threeRenderer = new THREE.WebGLRenderer({ antialias: true })
  threeRenderer.setSize(w, h)
  threeRenderer.setPixelRatio(window.devicePixelRatio)
  container.appendChild(threeRenderer.domElement)

  threeControls = new OrbitControls(threeCamera, threeRenderer.domElement)
  threeControls.enableDamping = true
  threeControls.dampingFactor = 0.05

  // Lights
  const ambientLight = new THREE.AmbientLight(0xffffff, 1.6)
  threeScene.add(ambientLight)
  const dirLight = new THREE.DirectionalLight(0xffffff, 1.5)
  dirLight.position.set(5, 10, 7)
  threeScene.add(dirLight)
  const dirLight2 = new THREE.DirectionalLight(0x8888ff, 0.5)
  dirLight2.position.set(-5, -3, -5)
  threeScene.add(dirLight2)

  // Grid
  const grid = new THREE.GridHelper(20, 20, 0xbbbbcc, 0xddddee)
  threeScene.add(grid)

  // Axes
  const axes = new THREE.AxesHelper(3)
  threeScene.add(axes)

  // Animate loop
  function animate () {
    threeAnimId = requestAnimationFrame(animate)
    threeControls.update()
    threeRenderer.render(threeScene, threeCamera)
  }
  animate()

  // Handle container resize
  const resizeObserver = new ResizeObserver(() => {
    if (!threeRenderer || !threeCamera || !container) return
    const nw = container.clientWidth
    const nh = container.clientHeight
    threeCamera.aspect = nw / nh
    threeCamera.updateProjectionMatrix()
    threeRenderer.setSize(nw, nh)
  })
  resizeObserver.observe(container)
  // Store for cleanup
  threeRenderer._resizeObserver = resizeObserver
}

async function addPlaceholderGeometry (fileName) {
  if (!threeScene) return
  const THREE = await import('three')

  // Stylized box representing the CAD file
  const geometry = new THREE.BoxGeometry(2, 1.5, 3)
  const material = new THREE.MeshPhongMaterial({
    color: 0x2196F3,
    transparent: true,
    opacity: 0.7,
    wireframe: wireframe.value
  })
  const mesh = new THREE.Mesh(geometry, material)
  mesh.name = 'cadModel'
  threeScene.add(mesh)

  // Edges outline
  const edges = new THREE.EdgesGeometry(geometry)
  const lineMaterial = new THREE.LineBasicMaterial({ color: 0x4FC3F7 })
  const wireframeMesh = new THREE.LineSegments(edges, lineMaterial)
  wireframeMesh.name = 'cadEdges'
  threeScene.add(wireframeMesh)

  // Canvas text label with filename
  const canvas = document.createElement('canvas')
  canvas.width = 512
  canvas.height = 64
  const ctx = canvas.getContext('2d')
  ctx.fillStyle = '#f0f4f8'
  ctx.fillRect(0, 0, 512, 64)
  ctx.fillStyle = '#1565C0'
  ctx.font = 'bold 20px Arial'
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'
  ctx.fillText(fileName, 256, 32)

  const texture = new THREE.CanvasTexture(canvas)
  const spriteMaterial = new THREE.SpriteMaterial({ map: texture })
  const sprite = new THREE.Sprite(spriteMaterial)
  sprite.position.set(0, 2.5, 0)
  sprite.scale.set(4, 0.5, 1)
  threeScene.add(sprite)
}

function updateWireframe () {
  if (!threeScene) return
  threeScene.traverse(child => {
    if (child.isMesh && child.material) {
      child.material.wireframe = wireframe.value
    }
  })
}

function resetCamera () {
  if (threeCamera && threeControls) {
    threeCamera.position.set(5, 5, 5)
    threeCamera.lookAt(0, 0, 0)
    threeControls.reset()
  }
}

function cleanup3D () {
  if (threeAnimId) cancelAnimationFrame(threeAnimId)
  if (threeRenderer) {
    if (threeRenderer._resizeObserver) {
      threeRenderer._resizeObserver.disconnect()
    }
    if (threeRenderer.domElement && threeRenderer.domElement.parentNode) {
      threeRenderer.domElement.parentNode.removeChild(threeRenderer.domElement)
    }
    if (typeof threeRenderer.dispose === 'function') {
      threeRenderer.dispose()
    }
  }
  threeRenderer = null
  threeScene = null
  threeCamera = null
  threeControls = null
  threeAnimId = null
}

function toggleMbseDomain (d) {
  const s = new Set(mbseHiddenDomains.value)
  s.has(d) ? s.delete(d) : s.add(d)
  mbseHiddenDomains.value = s
  renderMbseGraph()
}

async function openMbseGraph (file) {
  mbseGraphLoading.value = file.Id
  mbseGraphFileName.value = file.FileName
  mbseSelectedNode.value = null
  mbseHiddenDomains.value = new Set()
  mbseSearch.value = ''
  try {
    const token = localStorage.getItem('authToken')
    const res = await authApi.get(`/cameo/graph-file/${file.Id}`, { headers: { Authorization: `Bearer ${token}` } })
    mbseGraphData.value = res.data || { nodes: [], edges: [], domains: [], relationTypes: [] }
    mbseGraphDialog.value = true
    await nextTick()
    setTimeout(() => renderMbseGraph(), 100)
  } catch (e) {
    transError.value = 'MBSE Graph failed: ' + (e.response?.data?.error || e.message)
  } finally {
    mbseGraphLoading.value = null
  }
}

function renderMbseGraph () {
  mbseLayoutMode.value === 'grid' ? renderMbseGrid() : renderMbseForce()
}

function mbseCleanup () { if(mbseSim){mbseSim.stop();mbseSim=null}; if(mbseSvgEl.value) d3.select(mbseSvgEl.value).selectAll('*').remove() }

function mbseSetupSvg () {
  mbseCleanup()
  const svg = d3.select(mbseSvgEl.value)
  const rect = mbseSvgEl.value.parentElement.getBoundingClientRect()
  const w = rect.width || 900, h = rect.height || 600
  svg.attr('width', w).attr('height', h)
  const gRoot = svg.append('g')
  const zoom = d3.zoom().scaleExtent([0.05, 10]).on('zoom', e => gRoot.attr('transform', e.transform))
  svg.call(zoom)
  mbseZoomRef = zoom; mbseSvgRef = svg; mbseGRootRef = gRoot
  return { svg, gRoot, zoom, w, h }
}

function mbseGetData () {
  const nodes = (mbseGraphData.value.nodes || []).filter(n => !mbseHiddenDomains.value.has(n.domain))
  const nset = new Set(nodes.map(n => n.id))
  const edges = (mbseGraphData.value.edges || []).filter(e => nset.has(e.source) && nset.has(e.target))
  return { nodes, edges, nset }
}

function renderMbseGrid () {
  if (!mbseSvgEl.value) return
  const { gRoot, zoom, svg, w, h } = mbseSetupSvg()
  const { nodes, edges, nset } = mbseGetData()
  if (!nodes.length) return

  const NW=160,NH=34,NR=14,CG=50,RG=12,HH=40,cw=NW+CG
  const doms=[...new Set(nodes.map(n=>n.domain))].sort((a,b)=>(MBSE_DOMAIN_COLS[a]??99)-(MBSE_DOMAIN_COLS[b]??99))
  const dn={}; doms.forEach(d=>{dn[d]=nodes.filter(n=>n.domain===d)})
  const pos={}
  doms.forEach((d,ci)=>{dn[d].forEach((n,ri)=>{pos[n.id]={x:ci*cw+CG/2+NW/2,y:HH+ri*(NH+RG)+NH/2,domain:n.domain,name:n.name,description:n.description,id:n.id}})})
  const maxR=Math.max(...doms.map(d=>dn[d].length),1),tH=HH+maxR*(NH+RG)+40

  doms.forEach((d,i)=>{
    gRoot.append('rect').attr('x',i*cw+CG/2-6).attr('y',0).attr('width',NW+12).attr('height',tH).attr('fill',mbseDomainColor(d)).attr('opacity',0.04).attr('rx',6)
    gRoot.append('text').attr('x',i*cw+CG/2+NW/2).attr('y',24).attr('text-anchor','middle').attr('fill',mbseDomainColor(d)).attr('font-size','12px').attr('font-weight','700').text(d.toUpperCase())
  })

  const ep=gRoot.append('g').selectAll('path').data(edges.filter(e=>pos[e.source]&&pos[e.target])).join('path')
    .attr('d',d=>{const s=pos[d.source],t=pos[d.target]; if(!s||!t) return ''
      if(s.domain===t.domain){const mx=s.x+90; return `M${s.x+NW/2},${s.y}C${mx},${s.y} ${mx},${t.y} ${t.x+NW/2},${t.y}`}
      const c1=s.x+(t.x-s.x)*0.4,c2=s.x+(t.x-s.x)*0.6
      return `M${s.x+(t.x>s.x?NW/2:-NW/2)},${s.y}C${c1},${s.y} ${c2},${t.y} ${t.x+(t.x>s.x?-NW/2:NW/2)},${t.y}`})
    .attr('stroke',d=>mbseEdgeColor(d.type)).attr('stroke-width',1.8).attr('fill','none').attr('opacity',0.5)
    .attr('stroke-dasharray',d=>d.type==='partOf'?'5,4':null)

  const nd=Object.values(pos)
  const ng=gRoot.append('g').attr('class','nodes').selectAll('g').data(nd,d=>d.id).join('g')
    .attr('transform',d=>`translate(${d.x},${d.y})`).attr('cursor','pointer')
  ng.append('rect').attr('x',-NW/2).attr('y',-NH/2).attr('width',NW).attr('height',NH).attr('rx',NR).attr('ry',NR)
    .attr('fill','#fff').attr('fill-opacity',1).attr('stroke',d=>mbseDomainColor(d.domain)).attr('stroke-width',2)
  ng.append('text').attr('text-anchor','middle').attr('dy','0.35em').attr('fill','#333').attr('font-size','11px').attr('font-weight','500')
    .text(d=>d.name&&d.name.length>22?d.name.substring(0,21)+'…':(d.name||'')).append('title').text(d=>d.name)

  mbseAttachInteractions(ng,ep,svg)
  setTimeout(()=>mbseFitView(),50)
}

function renderMbseForce () {
  if (!mbseSvgEl.value) return
  const { gRoot, zoom, svg, w, h } = mbseSetupSvg()
  const { nodes: rawNodes, edges: rawEdges } = mbseGetData()
  if (!rawNodes.length) return

  const nodes = rawNodes.map(n => ({ ...n }))
  const nm = {}; nodes.forEach(n => { nm[n.id] = n })
  const edges = rawEdges.map(e => ({ source: e.source, target: e.target, type: e.type })).filter(e => nm[e.source] && nm[e.target])

  const NW=160,NH=34,NR=14
  const doms=[...new Set(nodes.map(n=>n.domain))].sort((a,b)=>(MBSE_DOMAIN_COLS[a]??99)-(MBSE_DOMAIN_COLS[b]??99))
  const colSp=Math.max(280,w/(doms.length+1)),di={}; doms.forEach((d,i)=>{di[d]=i})

  doms.forEach((d,i)=>{gRoot.append('text').attr('x',colSp*(i+1)).attr('y',28).attr('text-anchor','middle').attr('fill',mbseDomainColor(d)).attr('font-size','12px').attr('font-weight','700').text(d.toUpperCase())})

  mbseSim=d3.forceSimulation(nodes)
    .force('link',d3.forceLink(edges).id(d=>d.id).distance(130).strength(0.2))
    .force('charge',d3.forceManyBody().strength(-450))
    .force('x',d3.forceX(d=>colSp*(di[d.domain]+1)).strength(0.65))
    .force('y',d3.forceY(h/2).strength(0.04))
    .force('collision',d3.forceCollide(55)).alphaDecay(0.02)

  const ep=gRoot.append('g').selectAll('path').data(edges).join('path')
    .attr('stroke',d=>mbseEdgeColor(d.type)).attr('stroke-width',1.8).attr('fill','none').attr('opacity',0.45)
    .attr('stroke-dasharray',d=>d.type==='partOf'?'5,4':null)

  const ng=gRoot.append('g').attr('class','nodes').selectAll('g').data(nodes).join('g').attr('cursor','pointer')
    .call(d3.drag()
      .on('start',(ev,d)=>{if(!ev.active)mbseSim.alphaTarget(0.3).restart();d.fx=d.x;d.fy=d.y})
      .on('drag',(ev,d)=>{d.fx=ev.x;d.fy=ev.y})
      .on('end',(ev,d)=>{if(!ev.active)mbseSim.alphaTarget(0);d.fx=null;d.fy=null}))

  ng.append('rect').attr('x',-NW/2).attr('y',-NH/2).attr('width',NW).attr('height',NH).attr('rx',NR).attr('ry',NR)
    .attr('fill','#fff').attr('fill-opacity',1).attr('stroke',d=>mbseDomainColor(d.domain)).attr('stroke-width',2)
  ng.append('text').attr('text-anchor','middle').attr('dy','0.35em').attr('fill','#333').attr('font-size','11px').attr('font-weight','500')
    .text(d=>d.name&&d.name.length>22?d.name.substring(0,21)+'…':(d.name||'')).append('title').text(d=>d.name)

  mbseAttachInteractions(ng,ep,svg)

  mbseSim.on('tick',()=>{
    ep.attr('d',d=>{const dx=d.target.x-d.source.x,dy=d.target.y-d.source.y,dr=Math.sqrt(dx*dx+dy*dy)*1.3
      return `M${d.source.x},${d.source.y}A${dr},${dr} 0 0,1 ${d.target.x},${d.target.y}`})
    ng.attr('transform',d=>`translate(${d.x},${d.y})`)
  })
  mbseSim.on('end',()=>mbseFitView())
}

function mbseAttachInteractions (ng, ep, svg) {
  ng.on('mouseover',function(ev,d){
    const c=new Set([d.id])
    ep.attr('opacity',e=>{const s=e.source?.id||e.source,t=e.target?.id||e.target; if(s===d.id||t===d.id){c.add(s);c.add(t);return 1}return 0.06})
      .attr('stroke-width',e=>{const s=e.source?.id||e.source,t=e.target?.id||e.target;return(s===d.id||t===d.id)?3:1})
    ng.select('rect').attr('fill-opacity',n=>c.has(n.id)?0.35:0.05)
    ng.select('text').attr('opacity',n=>c.has(n.id)?1:0.15)
  })
  ng.on('mouseout',()=>{ep.attr('opacity',0.45).attr('stroke-width',1.8);ng.select('rect').attr('fill-opacity',0.15);ng.select('text').attr('opacity',1)})
  ng.on('click',(ev,d)=>{ev.stopPropagation();mbseSelectedNode.value=d})
  svg.on('click',()=>{mbseSelectedNode.value=null})
}

// Search highlighting for MBSE graph
watch(mbseSearch, (val) => {
  if (!mbseSvgEl.value) return
  const svg = d3.select(mbseSvgEl.value)
  const nodeGs = svg.selectAll('g g g') // nodes group > individual g elements
  if (!val || val.length < 2) {
    nodeGs.select('rect').attr('opacity', 1)
    nodeGs.select('text').attr('opacity', 1)
    return
  }
  const q = val.toLowerCase()
  nodeGs.select('rect').attr('opacity', d => d && d.name && d.name.toLowerCase().includes(q) ? 1 : 0.15)
  nodeGs.select('text').attr('opacity', d => d && d.name && d.name.toLowerCase().includes(q) ? 1 : 0.15)
})

function mbseZoomIn () {
  if (mbseSvgRef && mbseZoomRef) mbseSvgRef.transition().duration(300).call(mbseZoomRef.scaleBy, 1.5)
}
function mbseZoomOut () {
  if (mbseSvgRef && mbseZoomRef) mbseSvgRef.transition().duration(300).call(mbseZoomRef.scaleBy, 0.67)
}
function mbseFitView () {
  if (!mbseGRootRef || !mbseSvgRef || !mbseSvgEl.value) return
  const bounds = mbseGRootRef.node().getBBox(); if (bounds.width === 0) return
  const rect = mbseSvgEl.value.parentElement.getBoundingClientRect()
  const sc = Math.min(rect.width / (bounds.width + 120), rect.height / (bounds.height + 120), 2) * 0.92
  const tx = rect.width / 2 - (bounds.x + bounds.width / 2) * sc
  const ty = rect.height / 2 - (bounds.y + bounds.height / 2) * sc
  mbseSvgRef.transition().duration(500).call(mbseZoomRef.transform, d3.zoomIdentity.translate(tx, ty).scale(sc))
}

// Re-render when layout mode changes
watch(mbseLayoutMode, () => { if (mbseGraphData.value.nodes?.length) renderMbseGraph() })

onBeforeUnmount(() => { if(mbseSim){mbseSim.stop();mbseSim=null}; cleanup3D() })

// ── Helpers ──────────────────────────────────────────────────────────
function formatDate (d) { if (!d) return ''; try { return new Date(d).toLocaleString('en-US', { month:'short', day:'numeric', year:'numeric', hour:'numeric', minute:'2-digit', hour12:true }) } catch { return d } }
function formatFileSize (b) { if (!b) return '-'; if (b < 1024) return b+' B'; if (b < 1048576) return (b/1024).toFixed(1)+' KB'; return (b/1048576).toFixed(1)+' MB' }
function fileIcon (f) { return { PDF:'mdi-file-pdf-box',DOCX:'mdi-file-word-box',XLSX:'mdi-file-excel-box',ZIP:'mdi-folder-zip','3DXML':'mdi-cube-outline',STEP:'mdi-cube-outline',STP:'mdi-cube-outline',MZIP:'mdi-folder-zip',MDZIP:'mdi-folder-zip' }[(f||'').toUpperCase()] || 'mdi-file-outline' }
function fileIconColor (f) { return { PDF:'red',DOCX:'blue',XLSX:'green',ZIP:'amber','3DXML':'primary',STEP:'primary',MZIP:'purple',MDZIP:'purple' }[(f||'').toUpperCase()] || 'grey' }
function histIcon (a) { return { CREATED:'mdi-plus-circle',STATE_CHANGE:'mdi-swap-horizontal-circle',ASSIGNEE_CHANGED:'mdi-account-arrow-right',ASSIGNEE_WORK_DONE:'mdi-check-circle',UPDATED:'mdi-pencil-circle',FILES_UPLOADED:'mdi-cloud-upload',FILE_REMOVED:'mdi-delete-circle',CONTENT_ADDED:'mdi-file-plus',CONTENT_REMOVED:'mdi-file-remove',APPROVAL_ROUTE_CREATED:'mdi-route',APPROVAL_TASK_APPROVED:'mdi-check-decagram',APPROVAL_TASK_REJECTED:'mdi-close-octagon',APPROVAL_ROUTE_CANCELLED:'mdi-cancel' }[(a||'').toUpperCase()] || 'mdi-circle' }
function histIconClass (a) { return { CREATED:'hist-create',STATE_CHANGE:'hist-promote',ASSIGNEE_CHANGED:'hist-update',ASSIGNEE_WORK_DONE:'hist-approved',UPDATED:'hist-update',FILES_UPLOADED:'hist-upload',FILE_REMOVED:'hist-delete',CONTENT_ADDED:'hist-upload',CONTENT_REMOVED:'hist-delete',APPROVAL_ROUTE_CREATED:'hist-approval',APPROVAL_TASK_APPROVED:'hist-approved',APPROVAL_TASK_REJECTED:'hist-rejected',APPROVAL_ROUTE_CANCELLED:'hist-delete' }[(a||'').toUpperCase()] || 'hist-default' }
function histLabel (a) { return { CREATED:'Created this package',STATE_CHANGE:'Changed workflow state',ASSIGNEE_CHANGED:'Changed the assignee',ASSIGNEE_WORK_DONE:'Reported work done',UPDATED:'Updated package details',FILES_UPLOADED:'Uploaded files',FILE_REMOVED:'Removed a file',CONTENT_ADDED:'Added content',CONTENT_REMOVED:'Removed content',APPROVAL_ROUTE_CREATED:'Created approval route',APPROVAL_TASK_APPROVED:'Approved task',APPROVAL_TASK_REJECTED:'Rejected task',APPROVAL_ROUTE_CANCELLED:'Cancelled approval route' }[(a||'').toUpperCase()] || a }
</script>

<style scoped>
.pkg-detail-card { display: flex; flex-direction: column; }
.tab-content { padding: 16px 20px; }
.section-title { font-size: 14px; font-weight: 700; color: #1a1a2e; display: flex; align-items: center; margin-bottom: 12px; }

/* Section frames */
.section-frame { overflow: hidden; border: 1px solid #e0e4e8; }
.section-frame-header { padding: 8px 16px; background: #005685; color: white; font-size: 13px; font-weight: 600; display: flex; align-items: center; letter-spacing: 0.3px; }
.frame-toggle { cursor: pointer; user-select: none; } .frame-toggle:hover { filter: brightness(1.08); } .frame-toggle:focus-visible { outline: 2px solid #ffffff; outline-offset: -4px; }

/* Properties view mode */
.props-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
.prop-item { }
.prop-full { grid-column: 1 / -1; }
.prop-label { font-size: 11px; font-weight: 600; text-transform: uppercase; letter-spacing: 0.5px; color: #999; margin-bottom: 4px; }
.rev-list { border: 1px solid #e0e4e8; border-radius: 8px; padding: 2px 10px; max-height: 190px; overflow-y: auto; background: #fafbfc; }
.prop-value { font-size: 13px; color: #333; min-height: 20px; }

.status-chip-sm { display: inline-flex; align-items: center; gap: 5px; font-size: 12px; font-weight: 600; padding: 3px 10px; border-radius: 12px; }
.st-dot { width: 7px; height: 7px; border-radius: 50%; }
.st-draft { background: #e8f0fe; color: #1a73e8; } .st-draft .st-dot { background: #1a73e8; }
.st-preparing { background: #e6f4ea; color: #1e8e3e; } .st-preparing .st-dot { background: #1e8e3e; }
.st-review { background: #fef7e0; color: #e37400; } .st-review .st-dot { background: #e37400; }
.st-ready { background: #e0f7fa; color: #00838f; } .st-ready .st-dot { background: #00838f; }
.st-exchange { background: #e8eaf6; color: #3949ab; } .st-exchange .st-dot { background: #3949ab; }
.st-sent { background: #f1f1f1; color: #666; } .st-sent .st-dot { background: #999; }

/* Workflow stepper */
.workflow-stepper { display:flex; align-items:flex-start; position:relative; padding:0 8px; }
.wf-step { display:flex; flex-direction:column; align-items:center; position:relative; flex:1; min-width:0; }
.wf-circle { width:32px; height:32px; border-radius:50%; display:flex; align-items:center; justify-content:center; font-size:12px; font-weight:700; color:#999; background:#eee; border:2px solid #ddd; position:relative; z-index:2; transition:all .2s; }
.wf-done .wf-circle { background:#4CAF50; border-color:#4CAF50; color:white; }
.wf-active .wf-circle { background:#005685; border-color:#005685; color:white; box-shadow:0 0 0 4px rgba(0,86,133,.15); }
.wf-future .wf-circle { background:#f5f5f5; border-color:#ddd; color:#bbb; }
.wf-label { font-size:10px; font-weight:600; color:#999; margin-top:6px; text-align:center; white-space:nowrap; }
.wf-done .wf-label { color:#4CAF50; }
.wf-active .wf-label { color:#005685; }
.wf-line { position:absolute; top:15px; left:calc(50% + 18px); right:calc(-50% + 18px); height:2px; background:#ddd; z-index:1; }
.wf-line-done { background:#4CAF50; }
.wf-step:last-child .wf-line { display:none; }

/* History */
.history-list { display:flex; flex-direction:column; gap:10px; }
.history-item { display:flex; gap:12px; align-items:flex-start; }
.hist-icon { width:28px; height:28px; border-radius:50%; display:flex; align-items:center; justify-content:center; flex-shrink:0; }
.hist-promote { background:#4CAF50; } .hist-create { background:#005685; } .hist-update { background:#9C27B0; }
.hist-upload { background:#0288d1; } .hist-delete { background:#f44336; } .hist-default { background:#999; }
.hist-approval { background:#ff9800; } .hist-approved { background:#4CAF50; } .hist-rejected { background:#d32f2f; }
.hist-body { flex:1; } .hist-text { font-size:13px; color:#333; } .hist-detail { font-size:12px; color:#666; margin-top:2px; } .hist-meta { font-size:11px; color:#999; margin-top:2px; }

/* Drop zone */
.drop-zone { border:2px dashed #d0d0d0; border-radius:12px; padding:24px 20px; text-align:center; cursor:pointer; transition:all .2s; background:#fafbfc; }
.drop-zone:hover { border-color:#005685; background:#f0f6fb; }
.drop-active { border-color:#005685; background:#e3f0fa; border-style:solid; }
.drop-text { font-size:13px; color:#666; } .drop-hint { font-size:11px; color:#aaa; margin-top:4px; }

/* File list */
.file-list { display:flex; flex-direction:column; gap:6px; }
.file-row { display:flex; align-items:center; padding:8px 12px; background:#fafbfc; border-radius:8px; border:1px solid #f0f0f0; transition:background .12s; }
.file-row:hover { background:#f0f6fb; }
.file-info { flex:1; min-width:0; }
.file-name { font-size:13px; font-weight:600; color:#1a1a2e; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.file-meta { font-size:11px; color:#999; margin-top:1px; }

/* Approval routes */
.route-card { border:1px solid #e8e8e8; border-radius:12px; overflow:hidden; }
.route-header { display:flex; align-items:center; justify-content:space-between; padding:12px 16px; background:#fafbfc; border-bottom:1px solid #f0f0f0; }
.route-name { font-size:14px; font-weight:700; color:#1a1a2e; }
.route-meta { font-size:11px; color:#999; margin-top:2px; }
.route-instructions { padding:10px 16px; font-size:12px; color:#666; background:#fffde7; border-bottom:1px solid #f0f0f0; }
.task-list { padding:8px 0; }
.task-row { display:flex; align-items:center; padding:8px 16px; transition:background .12s; }
.task-row:hover { background:#fafcff; }
.task-info { flex:1; min-width:0; }
.task-name { font-size:13px; font-weight:500; color:#333; }
.task-comments { font-size:12px; color:#666; font-style:italic; margin-top:2px; }
.task-meta { font-size:11px; color:#999; margin-top:2px; }
.task-actions { flex-shrink:0; }

/* Contents tables */
.contents-table :deep(th) { font-size:11px !important; font-weight:700 !important; text-transform:uppercase; letter-spacing:.5px; }
.search-results-table :deep(th) { font-size:11px !important; font-weight:700 !important; text-transform:uppercase; letter-spacing:.5px; }
.search-results-table :deep(tr) { background: #fafcff; }
.search-part-type :deep(.v-field) { font-size:11px; min-height:30px; border-radius:6px; }

/* Model Type & Manifest */
.model-type-select { max-width:130px; min-width:110px; }
.model-type-select :deep(.v-field) { min-height:28px !important; font-size:11px !important; padding:0 6px !important; }
.model-type-select :deep(.v-field__input) { padding:2px 0 !important; min-height:28px !important; font-size:11px !important; }
.model-type-select :deep(.v-field__append-inner) { padding-top:2px !important; }
.manifest-btn { text-transform:none !important; font-weight:600; font-size:11px !important; letter-spacing:0; white-space:nowrap; }

/* 3D Viewer info panel */
.viewer3d-info {
  position: absolute;
  top: 12px;
  left: 12px;
  background: rgba(255,255,255,.95) !important;
  border: 1px solid #ddd;
  box-shadow: 0 2px 8px rgba(0,0,0,.08);
  z-index: 5;
}
</style>
