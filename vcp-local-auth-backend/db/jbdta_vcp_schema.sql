-- VCP database schema, generated 2026-12-10T20:17:17 from localhost/jbdta_vcp
IF DB_ID('jbdta_vcp') IS NULL CREATE DATABASE [jbdta_vcp];
GO
USE [jbdta_vcp];
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ApprovalRoutes](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[RouteStatus] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[DueDate] [datetime2](7) NULL,
	[Instructions] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedBy] [uniqueidentifier] NULL,
	[CreatedByName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[CompletedAt] [datetime2](7) NULL,
	[SeqNo] [int] IDENTITY(1,1) NOT NULL,
	[RouteTitle] [nvarchar](200) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[RouteName]  AS ('RT-'+right('000000000'+CONVERT([varchar](9),[SeqNo]),(9))) PERSISTED,
	[ApprovalMode] [nvarchar](10) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]') AND name = N'IX_ApprRoute_PackageId')
CREATE NONCLUSTERED INDEX [IX_ApprRoute_PackageId] ON [dbo].[ApprovalRoutes]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalRout__Id__6FE99F9F]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalRoutes] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalR__Route__70DDC3D8]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalRoutes] ADD  DEFAULT ('Active') FOR [RouteStatus]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalR__Creat__71D1E811]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalRoutes] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalR__Appro__45BE5BA9]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalRoutes] ADD  DEFAULT ('Any') FOR [ApprovalMode]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_ApprRoute_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes]  WITH CHECK ADD  CONSTRAINT [CK_ApprRoute_Status] CHECK  (([RouteStatus]='Cancelled' OR [RouteStatus]='Completed' OR [RouteStatus]='Active'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_ApprRoute_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes] CHECK CONSTRAINT [CK_ApprRoute_Status]
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ApprovalTasks](
	[Id] [uniqueidentifier] NOT NULL,
	[RouteId] [uniqueidentifier] NOT NULL,
	[ApproverName] [nvarchar](200) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ApproverEmail] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[TaskStatus] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Comments] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ActionDate] [datetime2](7) NULL,
	[EmailSentAt] [datetime2](7) NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]') AND name = N'IX_ApprTask_RouteId')
CREATE NONCLUSTERED INDEX [IX_ApprTask_RouteId] ON [dbo].[ApprovalTasks]
(
	[RouteId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]') AND name = N'IX_ApprTask_Status')
CREATE NONCLUSTERED INDEX [IX_ApprTask_Status] ON [dbo].[ApprovalTasks]
(
	[TaskStatus] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalTask__Id__778AC167]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalTasks] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalT__TaskS__787EE5A0]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalTasks] ADD  DEFAULT ('Pending') FOR [TaskStatus]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ApprovalT__Creat__797309D9]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ApprovalTasks] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_ApprTask_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]'))
ALTER TABLE [dbo].[ApprovalTasks]  WITH CHECK ADD  CONSTRAINT [CK_ApprTask_Status] CHECK  (([TaskStatus]='Cancelled' OR [TaskStatus]='Rejected' OR [TaskStatus]='Approved' OR [TaskStatus]='Pending'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_ApprTask_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]'))
ALTER TABLE [dbo].[ApprovalTasks] CHECK CONSTRAINT [CK_ApprTask_Status]
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[AppSettings]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[AppSettings](
	[SettingKey] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[SettingValue] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UpdatedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[SettingKey] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__AppSettin__Updat__2704CA5F]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[AppSettings] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[AuditLog]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[AuditLog](
	[Id] [bigint] IDENTITY(1,1) NOT NULL,
	[UserId] [uniqueidentifier] NULL,
	[Action] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Detail] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[IpAddress] [nvarchar](45) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[AuditLog]') AND name = N'IX_AuditLog_UserId')
CREATE NONCLUSTERED INDEX [IX_AuditLog_UserId] ON [dbo].[AuditLog]
(
	[UserId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__AuditLog__Create__3F466844]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[AuditLog] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageContents]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageContents](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[ContentType] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Name] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Title] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Revision] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PLMEnv] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ExportImport] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Maturity] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Owner] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PhysicalId] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Description] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[AddedBy] [uniqueidentifier] NULL,
	[AddedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[ModelType] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[SourceURL] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ConsumingApp] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PLMEnvironmentId] [uniqueidentifier] NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageContents]') AND name = N'IX_PkgContent_Name')
CREATE NONCLUSTERED INDEX [IX_PkgContent_Name] ON [dbo].[PackageContents]
(
	[Name] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageContents]') AND name = N'IX_PkgContent_PackageId')
CREATE NONCLUSTERED INDEX [IX_PkgContent_PackageId] ON [dbo].[PackageContents]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageConte__Id__619B8048]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageContents] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageCo__Added__628FA481]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageContents] ADD  DEFAULT (getutcdate()) FOR [AddedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageCo__Updat__6383C8BA]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageContents] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageExchangeStatus]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageExchangeStatus](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[PackageName] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[SentBy] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[SentAt] [datetime2](7) NOT NULL,
	[SentToMFTS] [bit] NOT NULL,
	[MFTSSentAt] [datetime2](7) NULL,
	[SentToSupplier] [bit] NOT NULL,
	[SupplierSentAt] [datetime2](7) NULL,
	[ReceivedBySupplier] [bit] NOT NULL,
	[ReceivedAt] [datetime2](7) NULL,
	[FailedToReceive] [bit] NOT NULL,
	[FailedAt] [datetime2](7) NULL,
	[SupplierName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Comments] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[ExportFileName] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ExportedAtLocale] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageExchangeStatus]') AND name = N'IX_ExchStatus_PackageId')
CREATE NONCLUSTERED INDEX [IX_ExchStatus_PackageId] ON [dbo].[PackageExchangeStatus]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageExchangeStatus]') AND name = N'IX_ExchStatus_SentAt')
CREATE NONCLUSTERED INDEX [IX_ExchStatus_SentAt] ON [dbo].[PackageExchangeStatus]
(
	[SentAt] DESC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageExcha__Id__160F4887]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__SentA__17036CC0]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT (getutcdate()) FOR [SentAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__SentT__17F790F9]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT ((0)) FOR [SentToMFTS]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__SentT__18EBB532]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT ((0)) FOR [SentToSupplier]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__Recei__19DFD96B]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT ((0)) FOR [ReceivedBySupplier]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__Faile__1AD3FDA4]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT ((0)) FOR [FailedToReceive]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__Creat__1BC821DD]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageEx__Updat__1CBC4616]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageExchangeStatus] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageFiles]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageFiles](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[FileName] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[FilePath] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[FileSize] [bigint] NULL,
	[FileFormat] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UploadedBy] [uniqueidentifier] NULL,
	[UploadedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageFiles]') AND name = N'IX_PackageFiles_PackageId')
CREATE NONCLUSTERED INDEX [IX_PackageFiles_PackageId] ON [dbo].[PackageFiles]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageFiles__Id__534D60F1]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageFiles] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageFi__Uploa__5441852A]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageFiles] ADD  DEFAULT (getutcdate()) FOR [UploadedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageHistory]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageHistory](
	[Id] [bigint] IDENTITY(1,1) NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[Action] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Detail] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[OldValue] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[NewValue] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UserId] [uniqueidentifier] NULL,
	[UserName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[IpAddress] [nvarchar](45) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageHistory]') AND name = N'IX_PkgHist_Action')
CREATE NONCLUSTERED INDEX [IX_PkgHist_Action] ON [dbo].[PackageHistory]
(
	[Action] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageHistory]') AND name = N'IX_PkgHist_CreatedAt')
CREATE NONCLUSTERED INDEX [IX_PkgHist_CreatedAt] ON [dbo].[PackageHistory]
(
	[CreatedAt] DESC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageHistory]') AND name = N'IX_PkgHist_PackageId')
CREATE NONCLUSTERED INDEX [IX_PkgHist_PackageId] ON [dbo].[PackageHistory]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageHi__Creat__68487DD7]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageHistory] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackagePLMEnvironments]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackagePLMEnvironments](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[PLMEnvironmentId] [uniqueidentifier] NULL,
	[Platform] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[SortOrder] [int] NOT NULL,
	[CreatedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackagePLMEn__Id__7755B73D]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackagePLMEnvironments] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackagePL__Platf__793DFFAF]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackagePLMEnvironments] ADD  DEFAULT ('3DX') FOR [Platform]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackagePL__SortO__7A3223E8]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackagePLMEnvironments] ADD  DEFAULT ((0)) FOR [SortOrder]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackagePL__Creat__7B264821]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackagePLMEnvironments] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
SET ARITHABORT ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Packages]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Packages](
	[Id] [uniqueidentifier] NOT NULL,
	[SeqNo] [int] IDENTITY(1,1) NOT NULL,
	[Name]  AS ('DDP-'+right('000000000'+CONVERT([varchar](9),[SeqNo]),(9))) PERSISTED,
	[Title] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](256) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Disclaimer] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[FilterByOrg] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ReceivingOrg] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ConsumingApp] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[PackageLevel] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ElementsRequired] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[TargetFormats] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[IsReleased] [bit] NOT NULL,
	[Status] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Revision] [nvarchar](10) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[CreatedBy] [uniqueidentifier] NULL,
	[Owner] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[ModelManifestType] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PLMEnvironmentId] [uniqueidentifier] NULL,
	[SourceType] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ContentMode] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Sources] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ProgramId] [uniqueidentifier] NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Name] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Packages]') AND name = N'IX_Packages_CreatedAt')
CREATE NONCLUSTERED INDEX [IX_Packages_CreatedAt] ON [dbo].[Packages]
(
	[CreatedAt] DESC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Packages]') AND name = N'IX_Packages_CreatedBy')
CREATE NONCLUSTERED INDEX [IX_Packages_CreatedBy] ON [dbo].[Packages]
(
	[CreatedBy] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Packages]') AND name = N'IX_Packages_Status')
CREATE NONCLUSTERED INDEX [IX_Packages_Status] ON [dbo].[Packages]
(
	[Status] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Id__4AB81AF0]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__IsRele__4BAC3F29]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT ((0)) FOR [IsReleased]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Status__4CA06362]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT ('Draft') FOR [Status]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Revisi__4D94879B]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT ('A') FOR [Revision]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Create__4E88ABD4]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Update__4F7CD00D]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Source__73852659]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT ('Single') FOR [SourceType]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Packages__Conten__74794A92]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Packages] ADD  DEFAULT ('Automatic') FOR [ContentMode]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageStateTransitions]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageStateTransitions](
	[Id] [int] IDENTITY(1,1) NOT NULL,
	[FromState] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ToState] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Action] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PackageWorkflow](
	[Id] [uniqueidentifier] NOT NULL,
	[PackageId] [uniqueidentifier] NOT NULL,
	[FromState] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ToState] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Action] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Comments] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PerformedBy] [uniqueidentifier] NULL,
	[PerformedByName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PerformedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]') AND name = N'IX_PkgWF_PackageId')
CREATE NONCLUSTERED INDEX [IX_PkgWF_PackageId] ON [dbo].[PackageWorkflow]
(
	[PackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]') AND name = N'IX_PkgWF_PerformedAt')
CREATE NONCLUSTERED INDEX [IX_PkgWF_PerformedAt] ON [dbo].[PackageWorkflow]
(
	[PerformedAt] DESC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageWorkf__Id__59063A47]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageWorkflow] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PackageWo__Perfo__59FA5E80]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PackageWorkflow] ADD  DEFAULT (getutcdate()) FOR [PerformedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_Action]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow]  WITH CHECK ADD  CONSTRAINT [CK_PkgWF_Action] CHECK  (([Action]='Reactivate' OR [Action]='Obsolete' OR [Action]='Create' OR [Action]='Demote' OR [Action]='Promote'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_Action]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow] CHECK CONSTRAINT [CK_PkgWF_Action]
GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_FromState]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow]  WITH CHECK ADD  CONSTRAINT [CK_PkgWF_FromState] CHECK  (([FromState]='Obsolete' OR [FromState]='Exchange' OR [FromState]='Released' OR [FromState]='In Approval' OR [FromState]='In Work' OR [FromState]='Draft'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_FromState]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow] CHECK CONSTRAINT [CK_PkgWF_FromState]
GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_ToState]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow]  WITH CHECK ADD  CONSTRAINT [CK_PkgWF_ToState] CHECK  (([ToState]='Obsolete' OR [ToState]='Exchange' OR [ToState]='Released' OR [ToState]='In Approval' OR [ToState]='In Work' OR [ToState]='Draft'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_PkgWF_ToState]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow] CHECK CONSTRAINT [CK_PkgWF_ToState]
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PasswordResetTokens]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PasswordResetTokens](
	[Id] [uniqueidentifier] NOT NULL,
	[UserId] [uniqueidentifier] NOT NULL,
	[Token] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ExpiresAt] [datetime2](7) NOT NULL,
	[UsedAt] [datetime2](7) NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Token] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PasswordResetTokens]') AND name = N'IX_PRT_Token')
CREATE NONCLUSTERED INDEX [IX_PRT_Token] ON [dbo].[PasswordResetTokens]
(
	[Token] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[PasswordResetTokens]') AND name = N'IX_PRT_UserId')
CREATE NONCLUSTERED INDEX [IX_PRT_UserId] ON [dbo].[PasswordResetTokens]
(
	[UserId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PasswordRese__Id__3A81B327]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PasswordResetTokens] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PasswordR__Creat__3B75D760]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PasswordResetTokens] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Permissions]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Permissions](
	[Id] [int] IDENTITY(1,1) NOT NULL,
	[PermKey] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[AllowedRoles] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[PermKey] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PLMEnvironments]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PLMEnvironments](
	[Id] [uniqueidentifier] NOT NULL,
	[ServerName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ServerUrl] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PassportUrl] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Platform] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Status] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Description] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[LastActivityAt] [datetime2](7) NULL,
	[InactiveSince] [datetime2](7) NULL,
	[CreatedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NULL,
	[UpdatedAt] [datetime2](7) NULL,
	[ServiceName] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ServiceSecret] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[ServerName] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnvironme__Id__503BEA1C]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnviro__Platf__51300E55]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT ('3DEXPERIENCE') FOR [Platform]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnviro__Statu__5224328E]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT ('Active') FOR [Status]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnviro__LastA__540C7B00]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT (getutcdate()) FOR [LastActivityAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnviro__Creat__55009F39]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PLMEnviro__Updat__55F4C372]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PLMEnvironments] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK__PLMEnviro__Statu__531856C7]') AND parent_object_id = OBJECT_ID(N'[dbo].[PLMEnvironments]'))
ALTER TABLE [dbo].[PLMEnvironments]  WITH CHECK ADD CHECK  (([Status]='Inactive' OR [Status]='Active'))
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ProgramPurgeHistory]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ProgramPurgeHistory](
	[Id] [uniqueidentifier] NOT NULL,
	[ProgramId] [uniqueidentifier] NULL,
	[ProgramCode] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[ProgramName] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PurgeRequestId] [uniqueidentifier] NULL,
	[Action] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Comments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[DDPsDeleted] [int] NULL,
	[SDDPsDeleted] [int] NULL,
	[PerformedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[PerformedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPurge__Id__0E391C95]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeHistory] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__DDPsD__0F2D40CE]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeHistory] ADD  DEFAULT ((0)) FOR [DDPsDeleted]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__SDDPs__10216507]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeHistory] ADD  DEFAULT ((0)) FOR [SDDPsDeleted]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__Perfo__11158940]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeHistory] ADD  DEFAULT (getutcdate()) FOR [PerformedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ProgramPurgeRequests]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ProgramPurgeRequests](
	[Id] [uniqueidentifier] NOT NULL,
	[ProgramId] [uniqueidentifier] NOT NULL,
	[Status] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[InactiveDays] [int] NOT NULL,
	[DDPCount] [int] NOT NULL,
	[SDDPCount] [int] NOT NULL,
	[RequestedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[RequestComments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[DecidedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[DecidedAt] [datetime2](7) NULL,
	[DecisionComments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ExtendDays] [int] NULL,
	[EmailSentAt] [datetime2](7) NULL,
	[ExecutedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ExecutedAt] [datetime2](7) NULL,
	[CreatedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPurge__Id__05A3D694]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__Statu__078C1F06]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT ('Pending') FOR [Status]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__Inact__0880433F]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT ((0)) FOR [InactiveDays]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__DDPCo__09746778]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT ((0)) FOR [DDPCount]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__SDDPC__0A688BB1]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT ((0)) FOR [SDDPCount]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramPu__Creat__0B5CAFEA]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramPurgeRequests] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Programs]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Programs](
	[Id] [uniqueidentifier] NOT NULL,
	[Code] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Name] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Status] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[InactiveSince] [datetime2](7) NULL,
	[LastActivityAt] [datetime2](7) NULL,
	[CreatedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NULL,
	[UpdatedAt] [datetime2](7) NULL,
	[PurgeApprovedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PurgeApprovedAt] [datetime2](7) NULL,
	[PurgeApprovalComments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PurgedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PurgedAt] [datetime2](7) NULL,
	[PurgedDDPCount] [int] NULL,
	[PurgedSDDPCount] [int] NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Code] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Programs__Id__7EF6D905]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Programs] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Programs__Status__7FEAFD3E]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Programs] ADD  DEFAULT ('Active') FOR [Status]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Programs__LastAc__00DF2177]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Programs] ADD  DEFAULT (getutcdate()) FOR [LastActivityAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Programs__Create__01D345B0]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Programs] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Programs__Update__02C769E9]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Programs] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ProgramUserGroupMembers]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ProgramUserGroupMembers](
	[Id] [uniqueidentifier] NOT NULL,
	[GroupId] [uniqueidentifier] NOT NULL,
	[UserId] [uniqueidentifier] NOT NULL,
	[AddedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[AddedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
 CONSTRAINT [UQ_ProgramUserGroupMember] UNIQUE NONCLUSTERED 
(
	[GroupId] ASC,
	[UserId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramUserG__Id__22401542]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramUserGroupMembers] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramUs__Added__24285DB4]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramUserGroupMembers] ADD  DEFAULT (getutcdate()) FOR [AddedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[ProgramUserGroups]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[ProgramUserGroups](
	[Id] [uniqueidentifier] NOT NULL,
	[ProgramId] [uniqueidentifier] NOT NULL,
	[GroupName] [nvarchar](300) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[CreatedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[ProgramId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramUserG__Id__1C873BEC]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramUserGroups] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__ProgramUs__Creat__1E6F845E]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[ProgramUserGroups] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PurgeHistory]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PurgeHistory](
	[Id] [uniqueidentifier] NOT NULL,
	[PurgeRequestId] [uniqueidentifier] NOT NULL,
	[PLMEnvironmentId] [uniqueidentifier] NOT NULL,
	[Action] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Detail] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[DDPsDeleted] [int] NULL,
	[SDDPsDeleted] [int] NULL,
	[PerformedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PerformedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeHistory__Id__634EBE90]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeHistory] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeHist__DDPsD__662B2B3B]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeHistory] ADD  DEFAULT ((0)) FOR [DDPsDeleted]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeHist__SDDPs__671F4F74]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeHistory] ADD  DEFAULT ((0)) FOR [SDDPsDeleted]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeHist__Perfo__681373AD]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeHistory] ADD  DEFAULT (getutcdate()) FOR [PerformedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[PurgeRequests]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[PurgeRequests](
	[Id] [uniqueidentifier] NOT NULL,
	[PLMEnvironmentId] [uniqueidentifier] NOT NULL,
	[RequestType] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Status] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[InactiveDays] [int] NOT NULL,
	[DDPCount] [int] NULL,
	[SDDPCount] [int] NULL,
	[ExtendedDays] [int] NULL,
	[ApprovedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ApprovedAt] [datetime2](7) NULL,
	[ApproverComments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CancelledBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CancelledAt] [datetime2](7) NULL,
	[CancelComments] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[EmailSentAt] [datetime2](7) NULL,
	[PurgeExecutedAt] [datetime2](7) NULL,
	[CreatedBy] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequest__Id__58D1301D]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequ__Statu__5BAD9CC8]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT ('Pending') FOR [Status]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequ__DDPCo__5D95E53A]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT ((0)) FOR [DDPCount]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequ__SDDPC__5E8A0973]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT ((0)) FOR [SDDPCount]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequ__Creat__5F7E2DAC]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT ('SYSTEM') FOR [CreatedBy]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__PurgeRequ__Creat__607251E5]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[PurgeRequests] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK__PurgeRequ__Reque__5AB9788F]') AND parent_object_id = OBJECT_ID(N'[dbo].[PurgeRequests]'))
ALTER TABLE [dbo].[PurgeRequests]  WITH CHECK ADD CHECK  (([RequestType]='ManualPurge' OR [RequestType]='AutoPurge'))
GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK__PurgeRequ__Statu__5CA1C101]') AND parent_object_id = OBJECT_ID(N'[dbo].[PurgeRequests]'))
ALTER TABLE [dbo].[PurgeRequests]  WITH CHECK ADD CHECK  (([Status]='Completed' OR [Status]='Extended' OR [Status]='Cancelled' OR [Status]='Rejected' OR [Status]='Approved' OR [Status]='Pending'))
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Roles]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Roles](
	[Id] [int] IDENTITY(1,1) NOT NULL,
	[Name] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Name] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Roles__CreatedAt__25869641]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Roles] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Sessions]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Sessions](
	[Id] [uniqueidentifier] NOT NULL,
	[UserId] [uniqueidentifier] NOT NULL,
	[Token] [nvarchar](512) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[RefreshToken] [nvarchar](512) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[IpAddress] [nvarchar](45) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UserAgent] [nvarchar](512) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ExpiresAt] [datetime2](7) NOT NULL,
	[IsRevoked] [bit] NOT NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Sessions]') AND name = N'IX_Sessions_Token')
CREATE NONCLUSTERED INDEX [IX_Sessions_Token] ON [dbo].[Sessions]
(
	[Token] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Sessions]') AND name = N'IX_Sessions_UserId')
CREATE NONCLUSTERED INDEX [IX_Sessions_UserId] ON [dbo].[Sessions]
(
	[UserId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Sessions__Id__33D4B598]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Sessions] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Sessions__IsRevo__34C8D9D1]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Sessions] ADD  DEFAULT ((0)) FOR [IsRevoked]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Sessions__Create__35BCFE0A]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Sessions] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[SupplierPackageFiles](
	[Id] [uniqueidentifier] NOT NULL,
	[SupplierPackageId] [uniqueidentifier] NOT NULL,
	[FileName] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[FilePath] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[FileSize] [bigint] NULL,
	[FileFormat] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UploadedBy] [uniqueidentifier] NULL,
	[UploadedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]') AND name = N'IX_SupPkgFiles_SupPkgId')
CREATE NONCLUSTERED INDEX [IX_SupPkgFiles_SupPkgId] ON [dbo].[SupplierPackageFiles]
(
	[SupplierPackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierPack__Id__2A164134]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackageFiles] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Uploa__2B0A656D]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackageFiles] ADD  DEFAULT (getutcdate()) FOR [UploadedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackageHistory]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[SupplierPackageHistory](
	[Id] [bigint] IDENTITY(1,1) NOT NULL,
	[SupplierPackageId] [uniqueidentifier] NOT NULL,
	[Action] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Detail] [nvarchar](max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[UserName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY] TEXTIMAGE_ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackageHistory]') AND name = N'IX_SupHist_PkgId')
CREATE NONCLUSTERED INDEX [IX_SupHist_PkgId] ON [dbo].[SupplierPackageHistory]
(
	[SupplierPackageId] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Creat__2FCF1A8A]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackageHistory] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
SET ARITHABORT ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackages]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[SupplierPackages](
	[Id] [uniqueidentifier] NOT NULL,
	[SeqNo] [int] IDENTITY(1,1) NOT NULL,
	[Name]  AS ('SDDP-'+right('000000000'+CONVERT([varchar](9),[SeqNo]),(9))) PERSISTED,
	[Title] [nvarchar](200) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Revision] [nvarchar](20) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Owner] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[PackageFileName] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[SourceFiles] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ManifestFiles] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ConsumingApp] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Sender] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[ImportStatus] [nvarchar](30) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[RejectionComment] [nvarchar](1000) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedBy] [uniqueidentifier] NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[PLMEnvironmentId] [uniqueidentifier] NULL,
	[ProgramId] [uniqueidentifier] NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Name] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackages]') AND name = N'IX_SupPkg_CreatedAt')
CREATE NONCLUSTERED INDEX [IX_SupPkg_CreatedAt] ON [dbo].[SupplierPackages]
(
	[CreatedAt] DESC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[SupplierPackages]') AND name = N'IX_SupPkg_ImportStatus')
CREATE NONCLUSTERED INDEX [IX_SupPkg_ImportStatus] ON [dbo].[SupplierPackages]
(
	[ImportStatus] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierPack__Id__2180FB33]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackages] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Revis__22751F6C]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackages] ADD  DEFAULT ('A') FOR [Revision]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Impor__236943A5]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackages] ADD  DEFAULT ('Pending') FOR [ImportStatus]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Creat__245D67DE]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackages] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__SupplierP__Updat__25518C17]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[SupplierPackages] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_SupPkg_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackages]'))
ALTER TABLE [dbo].[SupplierPackages]  WITH CHECK ADD  CONSTRAINT [CK_SupPkg_Status] CHECK  (([ImportStatus]='Failed' OR [ImportStatus]='Rejected' OR [ImportStatus]='Imported' OR [ImportStatus]='Ready For Import' OR [ImportStatus]='In Review' OR [ImportStatus]='Pending'))
GO
IF  EXISTS (SELECT * FROM sys.check_constraints WHERE object_id = OBJECT_ID(N'[dbo].[CK_SupPkg_Status]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackages]'))
ALTER TABLE [dbo].[SupplierPackages] CHECK CONSTRAINT [CK_SupPkg_Status]
GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[UserGroupMembers]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[UserGroupMembers](
	[Id] [uniqueidentifier] NOT NULL,
	[GroupId] [uniqueidentifier] NOT NULL,
	[UserId] [uniqueidentifier] NULL,
	[MemberName] [nvarchar](200) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[MemberEmail] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[MemberType] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[AddedAt] [datetime2](7) NOT NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroupMem__Id__41EDCAC5]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroupMembers] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__Membe__42E1EEFE]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroupMembers] ADD  DEFAULT ('User') FOR [MemberType]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__Added__43D61337]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroupMembers] ADD  DEFAULT (getutcdate()) FOR [AddedAt]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[UserGroups]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[UserGroups](
	[Id] [uniqueidentifier] NOT NULL,
	[Name] [nvarchar](200) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[GroupType] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Description] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[CreatedBy] [uniqueidentifier] NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[IsActive] [bit] NOT NULL,
	[ProgramId] [uniqueidentifier] NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[UserGroups]') AND name = N'IX_UserGroups_Program_Name')
CREATE UNIQUE NONCLUSTERED INDEX [IX_UserGroups_Program_Name] ON [dbo].[UserGroups]
(
	[ProgramId] ASC,
	[Name] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, IGNORE_DUP_KEY = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroups__Id__3C34F16F]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroups] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__Group__3D2915A8]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroups] ADD  DEFAULT ('Approval') FOR [GroupType]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__Creat__3E1D39E1]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroups] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__Updat__3F115E1A]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroups] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__UserGroup__IsAct__46B27FE2]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[UserGroups] ADD  DEFAULT ((1)) FOR [IsActive]
END

GO
SET ANSI_NULLS ON
GO
SET QUOTED_IDENTIFIER ON
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[Users]') AND type in (N'U'))
BEGIN
CREATE TABLE [dbo].[Users](
	[Id] [uniqueidentifier] NOT NULL,
	[Username] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[Email] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[PasswordHash] [nvarchar](255) COLLATE SQL_Latin1_General_CP1_CI_AS NOT NULL,
	[FirstName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[LastName] [nvarchar](100) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[RoleId] [int] NOT NULL,
	[IsActive] [bit] NOT NULL,
	[IsLocked] [bit] NOT NULL,
	[FailedLogins] [int] NOT NULL,
	[LastLoginAt] [datetime2](7) NULL,
	[CreatedAt] [datetime2](7) NOT NULL,
	[UpdatedAt] [datetime2](7) NOT NULL,
	[Phone] [nvarchar](50) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Address] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
	[Description] [nvarchar](500) COLLATE SQL_Latin1_General_CP1_CI_AS NULL,
PRIMARY KEY CLUSTERED 
(
	[Id] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Username] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY],
UNIQUE NONCLUSTERED 
(
	[Email] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, IGNORE_DUP_KEY = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
) ON [PRIMARY]
END
GO
SET ANSI_PADDING ON

GO
IF NOT EXISTS (SELECT * FROM sys.indexes WHERE object_id = OBJECT_ID(N'[dbo].[Users]') AND name = N'IX_Users_Email')
CREATE NONCLUSTERED INDEX [IX_Users_Email] ON [dbo].[Users]
(
	[Email] ASC
)WITH (PAD_INDEX = OFF, STATISTICS_NORECOMPUTE = OFF, SORT_IN_TEMPDB = OFF, DROP_EXISTING = OFF, ONLINE = OFF, ALLOW_ROW_LOCKS = ON, ALLOW_PAGE_LOCKS = ON) ON [PRIMARY]
GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__Id__2A4B4B5E]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT (newid()) FOR [Id]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__RoleId__2B3F6F97]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT ((2)) FOR [RoleId]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__IsActive__2C3393D0]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT ((1)) FOR [IsActive]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__IsLocked__2D27B809]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT ((0)) FOR [IsLocked]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__FailedLog__2E1BDC42]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT ((0)) FOR [FailedLogins]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__CreatedAt__2F10007B]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT (getutcdate()) FOR [CreatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.objects WHERE object_id = OBJECT_ID(N'[dbo].[DF__Users__UpdatedAt__300424B4]') AND type = 'D')
BEGIN
ALTER TABLE [dbo].[Users] ADD  DEFAULT (getutcdate()) FOR [UpdatedAt]
END

GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprRoute_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes]  WITH CHECK ADD  CONSTRAINT [FK_ApprRoute_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprRoute_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes] CHECK CONSTRAINT [FK_ApprRoute_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprRoute_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes]  WITH CHECK ADD  CONSTRAINT [FK_ApprRoute_Users] FOREIGN KEY([CreatedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprRoute_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalRoutes]'))
ALTER TABLE [dbo].[ApprovalRoutes] CHECK CONSTRAINT [FK_ApprRoute_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprTask_Routes]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]'))
ALTER TABLE [dbo].[ApprovalTasks]  WITH CHECK ADD  CONSTRAINT [FK_ApprTask_Routes] FOREIGN KEY([RouteId])
REFERENCES [dbo].[ApprovalRoutes] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ApprTask_Routes]') AND parent_object_id = OBJECT_ID(N'[dbo].[ApprovalTasks]'))
ALTER TABLE [dbo].[ApprovalTasks] CHECK CONSTRAINT [FK_ApprTask_Routes]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgContent_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageContents]'))
ALTER TABLE [dbo].[PackageContents]  WITH CHECK ADD  CONSTRAINT [FK_PkgContent_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgContent_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageContents]'))
ALTER TABLE [dbo].[PackageContents] CHECK CONSTRAINT [FK_PkgContent_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgContent_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageContents]'))
ALTER TABLE [dbo].[PackageContents]  WITH CHECK ADD  CONSTRAINT [FK_PkgContent_Users] FOREIGN KEY([AddedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgContent_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageContents]'))
ALTER TABLE [dbo].[PackageContents] CHECK CONSTRAINT [FK_PkgContent_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ExchStatus_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageExchangeStatus]'))
ALTER TABLE [dbo].[PackageExchangeStatus]  WITH CHECK ADD  CONSTRAINT [FK_ExchStatus_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_ExchStatus_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageExchangeStatus]'))
ALTER TABLE [dbo].[PackageExchangeStatus] CHECK CONSTRAINT [FK_ExchStatus_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PackageFiles_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageFiles]'))
ALTER TABLE [dbo].[PackageFiles]  WITH CHECK ADD  CONSTRAINT [FK_PackageFiles_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PackageFiles_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageFiles]'))
ALTER TABLE [dbo].[PackageFiles] CHECK CONSTRAINT [FK_PackageFiles_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PackageFiles_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageFiles]'))
ALTER TABLE [dbo].[PackageFiles]  WITH CHECK ADD  CONSTRAINT [FK_PackageFiles_Users] FOREIGN KEY([UploadedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PackageFiles_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageFiles]'))
ALTER TABLE [dbo].[PackageFiles] CHECK CONSTRAINT [FK_PackageFiles_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgHist_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageHistory]'))
ALTER TABLE [dbo].[PackageHistory]  WITH CHECK ADD  CONSTRAINT [FK_PkgHist_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgHist_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageHistory]'))
ALTER TABLE [dbo].[PackageHistory] CHECK CONSTRAINT [FK_PkgHist_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgHist_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageHistory]'))
ALTER TABLE [dbo].[PackageHistory]  WITH CHECK ADD  CONSTRAINT [FK_PkgHist_Users] FOREIGN KEY([UserId])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgHist_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageHistory]'))
ALTER TABLE [dbo].[PackageHistory] CHECK CONSTRAINT [FK_PkgHist_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__PackagePL__PLMEn__7849DB76]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackagePLMEnvironments]'))
ALTER TABLE [dbo].[PackagePLMEnvironments]  WITH CHECK ADD FOREIGN KEY([PLMEnvironmentId])
REFERENCES [dbo].[PLMEnvironments] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Packages_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[Packages]'))
ALTER TABLE [dbo].[Packages]  WITH CHECK ADD  CONSTRAINT [FK_Packages_Users] FOREIGN KEY([CreatedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Packages_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[Packages]'))
ALTER TABLE [dbo].[Packages] CHECK CONSTRAINT [FK_Packages_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgWF_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow]  WITH CHECK ADD  CONSTRAINT [FK_PkgWF_Packages] FOREIGN KEY([PackageId])
REFERENCES [dbo].[Packages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgWF_Packages]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow] CHECK CONSTRAINT [FK_PkgWF_Packages]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgWF_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow]  WITH CHECK ADD  CONSTRAINT [FK_PkgWF_Users] FOREIGN KEY([PerformedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PkgWF_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PackageWorkflow]'))
ALTER TABLE [dbo].[PackageWorkflow] CHECK CONSTRAINT [FK_PkgWF_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PRT_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PasswordResetTokens]'))
ALTER TABLE [dbo].[PasswordResetTokens]  WITH CHECK ADD  CONSTRAINT [FK_PRT_Users] FOREIGN KEY([UserId])
REFERENCES [dbo].[Users] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_PRT_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[PasswordResetTokens]'))
ALTER TABLE [dbo].[PasswordResetTokens] CHECK CONSTRAINT [FK_PRT_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__ProgramPu__Progr__0697FACD]') AND parent_object_id = OBJECT_ID(N'[dbo].[ProgramPurgeRequests]'))
ALTER TABLE [dbo].[ProgramPurgeRequests]  WITH CHECK ADD FOREIGN KEY([ProgramId])
REFERENCES [dbo].[Programs] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__ProgramUs__Group__2334397B]') AND parent_object_id = OBJECT_ID(N'[dbo].[ProgramUserGroupMembers]'))
ALTER TABLE [dbo].[ProgramUserGroupMembers]  WITH CHECK ADD FOREIGN KEY([GroupId])
REFERENCES [dbo].[ProgramUserGroups] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__ProgramUs__Progr__1D7B6025]') AND parent_object_id = OBJECT_ID(N'[dbo].[ProgramUserGroups]'))
ALTER TABLE [dbo].[ProgramUserGroups]  WITH CHECK ADD FOREIGN KEY([ProgramId])
REFERENCES [dbo].[Programs] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__PurgeHist__PLMEn__65370702]') AND parent_object_id = OBJECT_ID(N'[dbo].[PurgeHistory]'))
ALTER TABLE [dbo].[PurgeHistory]  WITH CHECK ADD FOREIGN KEY([PLMEnvironmentId])
REFERENCES [dbo].[PLMEnvironments] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__PurgeHist__Purge__6442E2C9]') AND parent_object_id = OBJECT_ID(N'[dbo].[PurgeHistory]'))
ALTER TABLE [dbo].[PurgeHistory]  WITH CHECK ADD FOREIGN KEY([PurgeRequestId])
REFERENCES [dbo].[PurgeRequests] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK__PurgeRequ__PLMEn__59C55456]') AND parent_object_id = OBJECT_ID(N'[dbo].[PurgeRequests]'))
ALTER TABLE [dbo].[PurgeRequests]  WITH CHECK ADD FOREIGN KEY([PLMEnvironmentId])
REFERENCES [dbo].[PLMEnvironments] ([Id])
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Sessions_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[Sessions]'))
ALTER TABLE [dbo].[Sessions]  WITH CHECK ADD  CONSTRAINT [FK_Sessions_Users] FOREIGN KEY([UserId])
REFERENCES [dbo].[Users] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Sessions_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[Sessions]'))
ALTER TABLE [dbo].[Sessions] CHECK CONSTRAINT [FK_Sessions_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkgFiles_SupPkg]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]'))
ALTER TABLE [dbo].[SupplierPackageFiles]  WITH CHECK ADD  CONSTRAINT [FK_SupPkgFiles_SupPkg] FOREIGN KEY([SupplierPackageId])
REFERENCES [dbo].[SupplierPackages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkgFiles_SupPkg]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]'))
ALTER TABLE [dbo].[SupplierPackageFiles] CHECK CONSTRAINT [FK_SupPkgFiles_SupPkg]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkgFiles_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]'))
ALTER TABLE [dbo].[SupplierPackageFiles]  WITH CHECK ADD  CONSTRAINT [FK_SupPkgFiles_Users] FOREIGN KEY([UploadedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkgFiles_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageFiles]'))
ALTER TABLE [dbo].[SupplierPackageFiles] CHECK CONSTRAINT [FK_SupPkgFiles_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupHist_SupPkg]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageHistory]'))
ALTER TABLE [dbo].[SupplierPackageHistory]  WITH CHECK ADD  CONSTRAINT [FK_SupHist_SupPkg] FOREIGN KEY([SupplierPackageId])
REFERENCES [dbo].[SupplierPackages] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupHist_SupPkg]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackageHistory]'))
ALTER TABLE [dbo].[SupplierPackageHistory] CHECK CONSTRAINT [FK_SupHist_SupPkg]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkg_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackages]'))
ALTER TABLE [dbo].[SupplierPackages]  WITH CHECK ADD  CONSTRAINT [FK_SupPkg_Users] FOREIGN KEY([CreatedBy])
REFERENCES [dbo].[Users] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_SupPkg_Users]') AND parent_object_id = OBJECT_ID(N'[dbo].[SupplierPackages]'))
ALTER TABLE [dbo].[SupplierPackages] CHECK CONSTRAINT [FK_SupPkg_Users]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_GroupMembers_Group]') AND parent_object_id = OBJECT_ID(N'[dbo].[UserGroupMembers]'))
ALTER TABLE [dbo].[UserGroupMembers]  WITH CHECK ADD  CONSTRAINT [FK_GroupMembers_Group] FOREIGN KEY([GroupId])
REFERENCES [dbo].[UserGroups] ([Id])
ON DELETE CASCADE
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_GroupMembers_Group]') AND parent_object_id = OBJECT_ID(N'[dbo].[UserGroupMembers]'))
ALTER TABLE [dbo].[UserGroupMembers] CHECK CONSTRAINT [FK_GroupMembers_Group]
GO
IF NOT EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Users_Roles]') AND parent_object_id = OBJECT_ID(N'[dbo].[Users]'))
ALTER TABLE [dbo].[Users]  WITH CHECK ADD  CONSTRAINT [FK_Users_Roles] FOREIGN KEY([RoleId])
REFERENCES [dbo].[Roles] ([Id])
GO
IF  EXISTS (SELECT * FROM sys.foreign_keys WHERE object_id = OBJECT_ID(N'[dbo].[FK_Users_Roles]') AND parent_object_id = OBJECT_ID(N'[dbo].[Users]'))
ALTER TABLE [dbo].[Users] CHECK CONSTRAINT [FK_Users_Roles]
GO
IF NOT EXISTS (SELECT 1 FROM [dbo].[Roles]) BEGIN
SET IDENTITY_INSERT [dbo].[Roles] ON;
INSERT [dbo].[Roles] ([Id], [Name], [Description], [CreatedAt]) VALUES (1, N'admin', N'Full administrator — can do everything', CAST(N'2026-11-16T15:16:16.3800000' AS DateTime2))
INSERT [dbo].[Roles] ([Id], [Name], [Description], [CreatedAt]) VALUES (2, N'creator', N'Can create packages, modify in Draft/In Work, promote up to In Approval, add/delete files', CAST(N'2026-11-16T15:16:16.3800000' AS DateTime2))
INSERT [dbo].[Roles] ([Id], [Name], [Description], [CreatedAt]) VALUES (3, N'leader', N'Can approve/reject packages, create approval routes', CAST(N'2026-11-16T15:16:16.3800000' AS DateTime2))
INSERT [dbo].[Roles] ([Id], [Name], [Description], [CreatedAt]) VALUES (4, N'viewer', N'Read-only access — view packages only', CAST(N'2026-11-23T12:27:31.0333333' AS DateTime2))
INSERT [dbo].[Roles] ([Id], [Name], [Description], [CreatedAt]) VALUES (5, N'sysadmin', N'System Administrator — full control including user deletion', CAST(N'2026-11-24T09:06:31.2200000' AS DateTime2))
SET IDENTITY_INSERT [dbo].[Roles] OFF;
END
GO
IF NOT EXISTS (SELECT 1 FROM [dbo].[PackageStateTransitions]) BEGIN
SET IDENTITY_INSERT [dbo].[PackageStateTransitions] ON;
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (8, N'Draft', N'In Work', N'Promote', N'Start working on package')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (9, N'In Work', N'In Approval', N'Promote', N'Submit for approval')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (10, N'In Approval', N'Released', N'Promote', N'Approve and release')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (11, N'Released', N'Exchange', N'Promote', N'Send to supplier exchange')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (12, N'Released', N'Obsolete', N'Obsolete', N'Mark obsolete from released')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (13, N'Exchange', N'Obsolete', N'Obsolete', N'Mark obsolete from exchange')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (14, N'In Approval', N'In Work', N'Demote', N'Reject back to work')
INSERT [dbo].[PackageStateTransitions] ([Id], [FromState], [ToState], [Action], [Description]) VALUES (15, N'In Work', N'Draft', N'Demote', N'Send back to draft')
SET IDENTITY_INSERT [dbo].[PackageStateTransitions] OFF;
END
GO
