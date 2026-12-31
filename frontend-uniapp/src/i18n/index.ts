import { ref } from 'vue'

export type Locale = 'zh' | 'en'
const STORAGE_KEY = 'eldercare_locale'
const DEBUG_KEY = 'eldercare_debug'

const messages: Record<Locale, Record<string, any>> = {
  zh: {
    common: {
      langToggle: '切换英文',
      elderTitle: '大字适老模式',
      elderOn: '已开启 · 大字号、高对比度、大按钮',
      elderOff: '点击开启适老界面',
      loading: '正在加载…',
      connecting: '正在连接服务…',
      retry: '重新连接',
      reload: '重新加载',
      submit: '确认提交',
      submitting: '提交中…',
      cancel: '取消',
      none: '无',
      empty: '暂无记录',
      demoNotice: '中英双语 · 适老界面',
      retryFailed: '加载失败，请稍后重试',
      medicalDisclaimer: '非医疗诊断',
      confirmCancel: '确认取消',
      keepIt: '先不取消',
      cancelConfirmTitle: '确认取消',
      cancelConfirmContent: '确定要取消这条记录吗？取消后不可恢复。',
      orderCreated: '下单成功：订单号 {no}，当前状态：{status}',
      bookingCreated: '预约成功：预约编号 {no}，当前状态：{status}',
      themeTitle: '外观主题',
      themeSystem: '跟随系统',
      themeLight: '浅色',
      themeDark: '深色',
      checkUpdate: '检查更新',
      versionHistory: '版本记录',
      upToDate: '当前已是最新版本',
      updateOffline: '暂无法连接更新服务，请稍后再试',
      currentVersion: '当前版本',
      updateTitle: '有新版本可用',
      updateRequired: '这个版本需要更新后才能继续使用。',
      updateLaterHint: '现在更新，或稍后再说（24 小时内不再提醒）。',
      updateLater: '稍后再说',
      goDownload: '去下载'
    },
    nav: {
      home: '安伴服务 · 智慧养老服务',
      appointment: '上门服务预约',
      orders: '服务订单',
      orderDetail: '订单详情',
      health: '梁秀兰的健康记录',
      tasks: '护理任务',
      taskRecord: '提交服务记录',
      tenantType: '选择机构类型',
      tenantOrg: '选择具体机构',
      tenantPhone: '手机号验证码登录'
    },
    browse: {
      badge: '公开浏览 · 中英双语 · 适老界面',
      eyebrow: '先浏览，需要时再登录',
      heroTitle: '安伴服务',
      heroSub: '智慧养老服务',
      intro: '无需登录即可浏览服务介绍、健康科普与下载说明；个人健康与订单信息仅在登录后显示。',
      aboutTitle: '关于安伴服务',
      aboutSub: '面向家属与照护团队',
      aboutBody: '安伴服务连接养老服务站、长辈、家属与护理人员，提供服务预约、订单查询、健康记录与任务处理。',
      serviceTitle: '服务内容',
      serviceSub: '由所属服务站提供',
      service1: '· 上门服务预约与订单查询（助浴、康复按摩、上门测血压）',
      service2: '· 血压、血糖、血氧、体温、心率健康记录',
      service3: '· 亲情通话入口与护理任务处理',
      scienceTitle: '健康科普',
      scienceSub: '日常监测参考阈值',
      science1: '血压 140/90 mmHg、空腹血糖 7.0 mmol/L、餐后血糖 10.0 mmol/L',
      science2: '血氧 95%、体温 37.5℃、心率 100 次/分',
      scienceNote: '非医疗诊断，数值异常请及时联系医护人员。',
      downloadTitle: '下载说明',
      downloadSub: '四个应用各司其职',
      download1: '安伴：长辈本人使用，查健康、亲情通话与语音问答',
      download2: '安伴健康：血压计模拟测量与指标上报',
      download3: '安伴服务：家属与护理员预约下单、任务处理',
      download4: '安伴管家：服务站后台管理',
      download5: '请从官网下载页获取对应安装包与版本记录。',
      featuresTitle: '关键功能 · 登录后使用',
      booking: '服务预约与下单',
      orders: '订单列表',
      bookingSub: '先验证手机号，再选机构与服务',
      health: '健康记录',
      healthSub: '登录后查看绑定长辈的健康记录',
      voice: '语音查数据',
      voiceSub: '登录后查询绑定长辈的健康数据',
      tasks: '护理任务',
      tasksSub: '登录后查看所属机构任务',
      call: '亲情通话',
      callSub: '登录后点选家属并发起通话入口',
      signIn: '手机号登录',
      promptTitle: '登录后继续使用',
      promptBody: '「{feature}」需要登录后查看个人数据。请先输入手机号与验证码完成身份验证，再选择机构；完成后将自动直达该功能，不会丢失当前选择。',
      promptSignInBody: '登录后先验证手机号与验证码，再选择所属机构，即可查看健康记录、亲情通话、语音查数据、服务预约与护理任务。',
      keepBrowsing: '先浏览',
      goSignIn: '去登录',
      footer: '未登录不展示个人数据 · 登录后直达原功能'
    },
    home: {
      heroTitle: '安伴服务',
      heroSub: '智慧养老服务',
      serviceStatus: '服务状态',
      connected: '服务正常',
      latestBp: '梁秀兰的最近一次血压',
      measuredAt: '测量时间：',
      source: '来源：',
      askVoice: 'AI 语音助手 · 查梁秀兰的血压',
      askSummary: 'AI 健康摘要 · 梁秀兰',
      asking: 'AI 查询中…',
      voicePrefix: '梁秀兰的 AI 回答：',
      aiNote: 'AI 生成说明：DeepSeek 负责意图理解与回答组织，数值来自梁秀兰的健康档案，非医疗诊断，不可用时降级规则引擎',
      voiceFail: 'AI 语音查询失败',
      familySection: '家属端',
      caregiverSection: '护理员端',
      serviceBooking: '服务预约',
      orderList: '订单列表',
      healthData: '健康数据',
      orderDetailBtn: '订单详情',
      latestOrders: '最新订单',
      taskList: '护理任务列表（{n} 笔订单）',
      loadError: '服务数据加载失败',
      unitBp: '毫米汞柱',
      sourceApp: '手机上报',
      sourceDemo: '档案记录',
      sourceMonitor: '血压计上报',
      familyCallNote: '安伴亲情通话：从梁秀兰的 3 位家属（儿子、女儿、孙女）中列表点选，确认后再拨打（通话入口占位，RTC 未接通，通话记录落库可查）'
    },
    appointment: {
      title: '家属上门服务预约',
      subtitle: '服务与档案信息',
      serviceType: '服务类型',
      serviceDate: '服务日期',
      serviceSlot: '服务时段',
      address: '服务地址',
      remark: '备注',
      idempotencyKey: '防重复提交标识',
      confirmSubmit: '确认预约',
      submitSuccess: '预约成功：{service} {date} {slot}',
      submitFail: '预约提交失败',
      loadFail: '预约列表加载失败',
      cancelFail: '取消预约失败',
      existing: '已有预约（梁秀兰）',
      cancelBooking: '取消预约',
      empty: '暂无预约',
      datePlaceholder: '请选择日期',
      orderTenant: '下单机构',
      orderTenantHint: '选择长辈已绑定的机构，订单按机构隔离',
      orderCreatedForTenant: '已向{tenant}下单：{no}（{status}），切换至该机构可查看订单'
    },
    orders: {
      title: '服务订单列表',
      all: '全部',
      orderNo: '订单号：{no}',
      timeSlot: '服务时段：{slot}',
      address: '地址：{addr}',
      viewDetail: '点击查看订单详情',
      empty: '暂无订单',
      loadFail: '订单加载失败'
    },
    orderDetail: {
      title: '订单详情',
      orderNo: '订单号：{no}',
      serviceSlot: '服务时段：{slot}',
      serviceAddress: '服务地址：{addr}',
      people: '家属：{family} · 老人：{elder} · 护理员：{caregiver}',
      createdAt: '创建时间：{time}',
      remark: '备注：{text}',
      advance: '推进状态：{from} → {to}',
      completed: '订单已完成',
      updateSuccess: '状态已更新为「{status}」',
      flowFail: '状态流转失败',
      loadFail: '订单详情加载失败',
      unassigned: '待分配',
      noRemark: '无'
    },
    health: {
      title: '梁秀兰的健康记录',
      subtitle: '梁秀兰的血压、心率、血糖，按测量时间倒序',
      recordTime: '测量时间：{time}',
      sourceApp: '手机上报',
      sourceDemo: '档案记录',
      sourceMonitor: '血压计上报',
      quickReport: '快捷上报血压',
      systolic: '收缩压（毫米汞柱）',
      diastolic: '舒张压（毫米汞柱）',
      systolicPlaceholder: '如 138',
      diastolicPlaceholder: '如 86',
      submitBp: '提交血压测量值',
      success: '血压上报成功，记录已更新',
      fail: '血压上报失败',
      validation: '请填写收缩压和舒张压',
      loadFail: '健康数据加载失败',
      unitBpm: '次/分',
      unitGlucose: '毫摩尔/升',
      unitBp: '毫米汞柱'
    },
    tasks: {
      heroTitle: '护理员工作台',
      heroSub: '陈素琴 · 任务接单与服务记录',
      taskNo: '任务 {n}',
      elderLabel: '老人：{name}',
      orderLabel: '关联订单：{no}',
      dueTime: '计划时间：{time}',
      serviceNote: '服务记录：{text}',
      measuredBp: '测量血压：{sys}/{dia} {unit} · 心率 {hr} {bpm}',
      accept: '确认接单',
      goRecord: '提交服务记录',
      empty: '暂无护理任务',
      acceptSuccess: '任务 {n} 已接单',
      acceptFail: '接单失败',
      loadFail: '护理任务加载失败'
    },
    taskRecord: {
      title: '提交服务记录',
      taskNo: '任务 {n} · {service}',
      noteLabel: '服务记录文字',
      notePlaceholder: '请输入本次护理服务情况',
      systolic: '收缩压',
      diastolic: '舒张压',
      heartRate: '心率',
      glucose: '血糖（毫摩尔/升）',
      submit: '确认提交服务记录',
      submitting: '提交中…',
      success: '服务记录已提交，测量值已写入健康档案',
      fail: '提交失败',
      loadFail: '任务加载失败'
    },
    voice: {
      query: '帮我查一下上次量的血压',
      summaryQuery: '帮我生成健康摘要',
      asking: '正在查询…',
      prefix: '播报：',
      answer: '梁秀兰最近一次血压为 {sys} 比 {dia} 毫米汞柱，测量时间 {time}。',
      noData: '暂未查到最近一次血压记录，请先上报测量值。',
      fail: '语音查询失败'
    },
    map: {
      services: {
        '助浴护理': '助浴护理', '康复按摩': '康复按摩', '上门测血压': '上门测血压', '陪伴问诊': '陪伴问诊'
      },
      statuses: {
        PENDING: '待接单', ACCEPTED: '已接单', IN_SERVICE: '服务中', COMPLETED: '已完成',
        ASSIGNED: '待接单', BOOKED: '已预约'
      },
      recordTypes: { BLOOD_PRESSURE: '血压', HEART_RATE: '心率', BLOOD_GLUCOSE: '血糖' },
      sources: {
        H5_DEMO: '手机上报', DEMO: '档案记录',
        'IOT:MQTT:BP-DEMO-001': '血压计上报', 'IOT:MQTT:BP-DEMO-002': '血压计上报',
        'IOT:HTTP:BP-DEMO-001': '血压计上报', 'IOT:HTTP:BP-DEMO-002': '血压计上报'
      },
      names: {
        '梁秀兰': '梁秀兰', '梁志远': '梁志远', '陈素琴': '陈素琴',
        '郑瑞昌': '郑瑞昌', '郑海燕': '郑海燕', '邱国安': '邱国安', '邱文静': '邱文静',
        '顾秋兰': '顾秋兰', '顾明轩': '顾明轩', '林晓燕': '林晓燕',
        '许玉琴': '许玉琴', '许建平': '许建平'
      },
      addresses: {
        '榕安社区 1 号楼 101': '榕安社区 1 号楼 101',
        '榕安社区 2 号楼 202': '榕安社区 2 号楼 202',
        '榕安社区 3 号楼 301': '榕安社区 3 号楼 301',
        '榕安邻里照护站': '榕安邻里照护站',
        '松和院区 1 号楼 101': '松和院区 1 号楼 101',
        '松和院区 2 号楼 202': '松和院区 2 号楼 202',
        '松和长者颐养中心': '松和长者颐养中心'
      },
      notes: {
        '档案记录': '档案记录', '演示订单': '演示订单', '演示预约': '演示预约',
        '已完成上门护理，测量生命体征并叮嘱按时用药': '已完成上门护理，测量生命体征并叮嘱按时用药'
      }
    }
  },
  en: {
    common: {
      langToggle: 'Switch to Chinese',
      elderTitle: 'Large Text Mode',
      elderOn: 'Enabled · Larger text, higher contrast, larger buttons',
      elderOff: 'Tap to enable accessible view',
      loading: 'Loading…',
      connecting: 'Connecting to service…',
      retry: 'Reconnect',
      reload: 'Reload',
      submit: 'Confirm',
      submitting: 'Submitting…',
      cancel: 'Cancel',
      none: 'None',
      empty: 'No records yet',
      demoNotice: 'Bilingual · Senior-friendly',
      retryFailed: 'Failed to load. Please try again.',
      medicalDisclaimer: 'Not medical diagnosis',
      confirmCancel: 'Confirm cancel',
      keepIt: 'Keep it',
      cancelConfirmTitle: 'Confirm cancellation',
      cancelConfirmContent: 'Cancel this record? This cannot be undone.',
      orderCreated: 'Order placed: {no}, status: {status}',
      bookingCreated: 'Booking confirmed: {no}, status: {status}',
      themeTitle: 'Appearance',
      themeSystem: 'System',
      themeLight: 'Light',
      themeDark: 'Dark',
      checkUpdate: 'Check for Updates',
      versionHistory: 'Version History',
      upToDate: 'You are on the latest version',
      updateOffline: 'Update service unavailable. Please try again later.',
      currentVersion: 'Current version',
      updateTitle: 'New Version Available',
      updateRequired: 'This update is required to continue.',
      updateLaterHint: 'Download now, or choose Later (no reminder for 24 hours).',
      updateLater: 'Later',
      goDownload: 'Download'
    },
    nav: {
      home: 'Anban Service · Elder Care Service',
      appointment: 'Home Visit Booking',
      orders: 'Service Orders',
      orderDetail: 'Order Details',
      health: 'Liang Xiulan’s Health Records',
      tasks: 'Care Tasks',
      taskRecord: 'Submit Care Record',
      tenantType: 'Choose Organisation Type',
      tenantOrg: 'Choose Organisation',
      tenantPhone: 'Phone Code Sign-in'
    },
    browse: {
      badge: 'Public browsing · Bilingual · Senior-friendly',
      eyebrow: 'Browse first, sign in when needed',
      heroTitle: 'Anban Service',
      heroSub: 'Smart Elder Care Service',
      intro: 'Browse service information, health education and app download guidance without signing in. Personal health and order records stay hidden until you sign in.',
      aboutTitle: 'About Anban Service',
      aboutSub: 'For families and care teams',
      aboutBody: 'Anban Service connects care stations, seniors, families and caregivers for home visits, orders, health records and task handling.',
      serviceTitle: 'Services',
      serviceSub: 'Provided by your care station',
      service1: '· Home visit booking and order tracking (bathing, rehabilitation massage, blood pressure check)',
      service2: '· Health records for blood pressure, glucose, oxygen, temperature and heart rate',
      service3: '· Family call entry and caregiver tasks',
      scienceTitle: 'Health education',
      scienceSub: 'Daily monitoring reference thresholds',
      science1: 'Blood pressure 140/90 mmHg, fasting glucose 7.0 mmol/L, postprandial glucose 10.0 mmol/L',
      science2: 'Oxygen 95%, temperature 37.5°C, heart rate 100 bpm',
      scienceNote: 'Not medical diagnosis. Contact a clinician if readings are unusual.',
      downloadTitle: 'Download guide',
      downloadSub: 'Four apps, each with a clear role',
      download1: 'Anban: for seniors — health records, family calls and voice Q&A',
      download2: 'Anban Health: blood pressure monitor simulation and readings upload',
      download3: 'Anban Service: family booking and caregiver tasks',
      download4: 'Anban Manager: care station administration',
      download5: 'Get install packages and version history from the official download page.',
      featuresTitle: 'Key features · Sign in to use',
      booking: 'Service booking',
      orders: 'Order list',
      bookingSub: 'Verify your phone first, then choose an organisation and service',
      health: 'Health records',
      healthSub: 'View the bound senior’s health records after signing in',
      voice: 'Voice health query',
      voiceSub: 'Ask about the bound senior’s health data after signing in',
      tasks: 'Caregiver tasks',
      tasksSub: 'View tasks for your organisation after signing in',
      call: 'Family call',
      callSub: 'Choose a family contact after signing in',
      signIn: 'Phone sign-in',
      promptTitle: 'Sign in to continue',
      promptBody: '“{feature}” requires sign-in to show personal data. Verify your phone number and code first, then choose an organisation; you will go straight to that feature without losing your choice.',
      promptSignInBody: 'Verify your phone number and code first, then choose your organisation to use health records, family calls, voice queries, booking and care tasks.',
      keepBrowsing: 'Keep browsing',
      goSignIn: 'Sign in',
      footer: 'No personal data shown while signed out · Go straight to your chosen feature after sign-in'
    },
    home: {
      heroTitle: 'Anban Service',
      heroSub: 'Smart Elder Care Service',
      serviceStatus: 'Service Status',
      connected: 'Service ready',
      latestBp: 'Liang Xiulan’s Latest Blood Pressure',
      measuredAt: 'Measured at: ',
      source: 'Source: ',
      askVoice: 'AI Voice Assistant · Liang Xiulan’s BP',
      askSummary: 'AI Health Summary · Liang Xiulan',
      asking: 'AI Checking…',
      voicePrefix: 'Liang Xiulan’s AI Reply: ',
      aiNote: 'AI generation note: DeepSeek understands intent and composes the reply; values come from Liang Xiulan’s health records, not medical diagnosis, with rule fallback when unavailable',
      voiceFail: 'AI voice query failed',
      familySection: 'Family',
      caregiverSection: 'Care Staff',
      serviceBooking: 'Book a Visit',
      orderList: 'Orders',
      healthData: 'Health Records',
      orderDetailBtn: 'Order Details',
      latestOrders: 'Recent Orders',
      taskList: 'Care Tasks ({n} orders)',
      loadError: 'Failed to load service data',
      unitBp: 'mmHg',
      sourceApp: 'App Submission',
      sourceDemo: 'Profile Record',
      sourceMonitor: 'Monitor Reading',
      familyCallNote: 'Anban family calls: choose from Liang Xiulan’s 3 family members (Son, Daughter, Granddaughter), then confirm to call (call entry placeholder, RTC not connected, call records persisted and queryable)'
    },
    appointment: {
      title: 'Book a Home Visit',
      subtitle: 'Service and profile information',
      serviceType: 'Service Type',
      serviceDate: 'Service Date',
      serviceSlot: 'Time Slot',
      address: 'Service Address',
      remark: 'Notes',
      idempotencyKey: 'Duplicate Submission Key',
      confirmSubmit: 'Confirm Booking',
      submitSuccess: 'Booking confirmed: {service} on {date}, {slot}',
      submitFail: 'Failed to submit booking',
      loadFail: 'Failed to load bookings',
      cancelFail: 'Failed to cancel booking',
      existing: 'Existing Bookings (Liang Xiulan)',
      cancelBooking: 'Cancel Booking',
      empty: 'No bookings yet',
      datePlaceholder: 'Select a date',
      orderTenant: 'Ordering Organisation',
      orderTenantHint: 'Choose a bound organisation; orders are isolated by organisation',
      orderCreatedForTenant: 'Order placed with {tenant}: {no} ({status}). Switch to that organisation to view it.'
    },
    orders: {
      title: 'Service Orders',
      all: 'All',
      orderNo: 'Order number: {no}',
      timeSlot: 'Time slot: {slot}',
      address: 'Address: {addr}',
      viewDetail: 'Tap to view order details',
      empty: 'No orders yet',
      loadFail: 'Failed to load orders'
    },
    orderDetail: {
      title: 'Order Details',
      orderNo: 'Order number: {no}',
      serviceSlot: 'Time slot: {slot}',
      serviceAddress: 'Service address: {addr}',
      people: 'Family: {family} · Senior: {elder} · Caregiver: {caregiver}',
      createdAt: 'Created at: {time}',
      remark: 'Notes: {text}',
      advance: 'Advance status: {from} → {to}',
      completed: 'Order completed',
      updateSuccess: 'Status updated to {status}',
      flowFail: 'Failed to update status',
      loadFail: 'Failed to load order details',
      unassigned: 'Unassigned',
      noRemark: 'None'
    },
    health: {
      title: 'Liang Xiulan’s Health Records',
      subtitle: 'Liang Xiulan’s blood pressure, heart rate and glucose, newest first',
      recordTime: 'Measured at: {time}',
      sourceApp: 'App Submission',
      sourceDemo: 'Profile Record',
      sourceMonitor: 'Monitor Reading',
      quickReport: 'Quick Blood Pressure Entry',
      systolic: 'Systolic (mmHg)',
      diastolic: 'Diastolic (mmHg)',
      systolicPlaceholder: 'e.g. 138',
      diastolicPlaceholder: 'e.g. 86',
      submitBp: 'Submit Reading',
      success: 'Reading saved and health records updated',
      fail: 'Failed to submit reading',
      validation: 'Please enter both systolic and diastolic values',
      loadFail: 'Failed to load health records',
      unitBpm: 'bpm',
      unitGlucose: 'mmol/L',
      unitBp: 'mmHg'
    },
    tasks: {
      heroTitle: 'Caregiver Workspace',
      heroSub: 'Chen Suqin · Accept tasks and submit care records',
      taskNo: 'Task {n}',
      elderLabel: 'Senior: {name}',
      orderLabel: 'Linked order: {no}',
      dueTime: 'Scheduled: {time}',
      serviceNote: 'Care note: {text}',
      measuredBp: 'Blood pressure: {sys}/{dia} {unit} · Heart rate {hr} {bpm}',
      accept: 'Accept Task',
      goRecord: 'Submit Care Record',
      empty: 'No care tasks yet',
      acceptSuccess: 'Task {n} accepted',
      acceptFail: 'Failed to accept task',
      loadFail: 'Failed to load care tasks'
    },
    taskRecord: {
      title: 'Submit Care Record',
      taskNo: 'Task {n} · {service}',
      noteLabel: 'Care Note',
      notePlaceholder: 'Describe this home care visit',
      systolic: 'Systolic',
      diastolic: 'Diastolic',
      heartRate: 'Heart Rate',
      glucose: 'Glucose (mmol/L)',
      submit: 'Submit Care Record',
      submitting: 'Submitting…',
      success: 'Care record submitted and health records updated',
      fail: 'Failed to submit care record',
      loadFail: 'Failed to load task'
    },
    voice: {
      query: 'What was my last blood pressure reading?',
      summaryQuery: '帮我生成健康摘要',
      asking: 'Checking…',
      prefix: 'Spoken reply: ',
      answer: 'Liang Xiulan’s latest blood pressure is {sys} over {dia} mmHg, measured at {time}.',
      noData: 'No recent blood pressure reading was found. Please submit a reading first.',
      fail: 'Voice query failed'
    },
    map: {
      services: {
        '助浴护理': 'Bathing Care', '康复按摩': 'Rehabilitation Massage',
        '上门测血压': 'Home Blood Pressure Check', '陪伴问诊': 'Companion Consultation',
        '验证助浴': 'Verified Bathing Care'
      },
      statuses: {
        PENDING: 'Awaiting Acceptance', ACCEPTED: 'Accepted', IN_SERVICE: 'In Service', COMPLETED: 'Completed',
        ASSIGNED: 'Awaiting Acceptance', BOOKED: 'Booked'
      },
      recordTypes: { BLOOD_PRESSURE: 'Blood Pressure', HEART_RATE: 'Heart Rate', BLOOD_GLUCOSE: 'Blood Glucose' },
      sources: {
        H5_DEMO: 'App Submission', DEMO: 'Profile Record',
        'IOT:MQTT:BP-DEMO-001': 'Monitor Reading', 'IOT:MQTT:BP-DEMO-002': 'Monitor Reading',
        'IOT:HTTP:BP-DEMO-001': 'Monitor Reading', 'IOT:HTTP:BP-DEMO-002': 'Monitor Reading'
      },
      names: {
        '梁秀兰': 'Liang Xiulan', '梁志远': 'Liang Zhiyuan', '陈素琴': 'Chen Suqin',
        '郑瑞昌': 'Zheng Ruichang', '郑海燕': 'Zheng Haiyan', '邱国安': 'Qiu Guoan', '邱文静': 'Qiu Wenjing',
        '顾秋兰': 'Gu Qiulan', '顾明轩': 'Gu Mingxuan', '林晓燕': 'Lin Xiaoyan',
        '许玉琴': 'Xu Yuqin', '许建平': 'Xu Jianping'
      },
      addresses: {
        '榕安社区 1 号楼 101': 'Rong’an Community, Bldg 1, Unit 101',
        '榕安社区 2 号楼 202': 'Rong’an Community, Bldg 2, Unit 202',
        '榕安社区 3 号楼 301': 'Rong’an Community, Bldg 3, Unit 301',
        '榕安邻里照护站': 'Rong’an Neighbourhood Care Station',
        '松和院区 1 号楼 101': 'Songhe Campus, Bldg 1, Unit 101',
        '松和院区 2 号楼 202': 'Songhe Campus, Bldg 2, Unit 202',
        '松和长者颐养中心': 'Songhe Senior Care Centre'
      },
      notes: {
        '档案记录': 'Profile record', '演示订单': 'Demo order', '演示预约': 'Demo booking',
        '已完成上门护理，测量生命体征并叮嘱按时用药': 'Home care completed; vital signs checked and medication reminders given',
        '待接单': 'Awaiting acceptance', '待提交服务记录': 'Pending care record', '公网真实下单验收': 'Public live order verification'
      }
    }
  }
}

function readLocale(): Locale {
  try {
    // #ifdef H5
    if (typeof window !== 'undefined') {
      const q = new URLSearchParams(window.location.search).get('lang')
      if (q === 'en' || q === 'zh') return q
      return localStorage.getItem(STORAGE_KEY) === 'en' ? 'en' : 'zh'
    }
    // #endif
    return uni.getStorageSync(STORAGE_KEY) === 'en' ? 'en' : 'zh'
  } catch (e) { return 'zh' }
}

export const locale = ref<Locale>(readLocale())

export function initI18n() {
  setLocale(locale.value)
}

export function setLocale(next: Locale) {
  locale.value = next === 'en' ? 'en' : 'zh'
  try {
    uni.setStorageSync(STORAGE_KEY, locale.value)
    // #ifdef H5
    if (typeof document !== 'undefined') document.documentElement.lang = locale.value === 'zh' ? 'zh-CN' : 'en'
    // #endif
  } catch (e) {}
}

export function toggleLocale() {
  setLocale(locale.value === 'zh' ? 'en' : 'zh')
}

export function isDebug(): boolean {
  try {
    // #ifdef H5
    if (typeof window !== 'undefined') {
      if (new URLSearchParams(window.location.search).get('debug') === '1') return true
      if (localStorage.getItem(DEBUG_KEY) === '1') return true
    }
    // #endif
    return uni.getStorageSync(DEBUG_KEY) === '1'
  } catch (e) { return false }
}

export function t(path: string, params?: Record<string, string | number>): string {
  const parts = path.split('.')
  let cur: any = messages[locale.value]
  for (const p of parts) {
    if (cur == null) return path
    cur = cur[p]
  }
  let out = typeof cur === 'string' ? cur : ''
  if (params) {
    for (const [k, v] of Object.entries(params)) out = out.split('{' + k + '}').join(String(v))
  }
  return out
}

export function canonicalNote(value: string): string {
  const enToZh: Record<string, string> = {
    'Profile record': '档案记录',
    'Demo order': '演示订单',
    'Demo booking': '演示预约',
    'Home care completed; vital signs checked and medication reminders given': '已完成上门护理，测量生命体征并叮嘱按时用药'
  }
  return enToZh[value] || value
}

export function mapValue(group: 'services' | 'statuses' | 'recordTypes' | 'sources' | 'names' | 'addresses' | 'notes', value?: string | null): string {
  if (!value) return ''
  const table = messages[locale.value].map[group] || {}
  const mapped = table[value]
  if (mapped) return mapped
  // 英文态遇到未登记的中文业务词条时回退中性文案，避免界面中英混排
  if (locale.value === 'en' && /[\u4e00-\u9fff]/.test(value)) return 'Profile record'
  return value
}

export function setNavTitle(key: string) {
  uni.setNavigationBarTitle({ title: t(key) })
}

export function voiceAnswerLocalized(raw: string, latestBp?: { systolic?: number; diastolic?: number; measuredAt?: string } | null): string {
  if (locale.value === 'zh') return raw
  const m = String(raw || '').match(/(\d+)\s*比\s*(\d+)\s*毫米汞柱/)
  if (m) return t('voice.answer', { sys: m[1], dia: m[2], time: latestBp?.measuredAt || '' })
  if (latestBp?.systolic) return t('voice.answer', { sys: latestBp.systolic, dia: latestBp.diastolic, time: latestBp.measuredAt || '' })
  return t('voice.noData')
}
