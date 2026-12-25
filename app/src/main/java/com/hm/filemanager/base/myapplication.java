package com.hm.filemanager.base;

import android.app.Application;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;

public class myapplication extends Application {

	@Override
	public void onCreate() {
		LogDog.init(this);
		MediaScan.init(this);
		RecycleBin.init(this);
		Thread.setDefaultUncaughtExceptionHandler(new MyUncaughtExceptionHandler());
		super.onCreate();
		registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
			@Override
			public void onActivityCreated(android.app.Activity activity, android.os.Bundle savedInstanceState) {
			}

			@Override
			public void onActivityStarted(android.app.Activity activity) {
			}

			@Override
			public void onActivityResumed(android.app.Activity activity) {
				TaskError.setForeground(activity);
			}

			@Override
			public void onActivityPaused(android.app.Activity activity) {
				TaskError.clearForeground(activity);
			}

			@Override
			public void onActivityStopped(android.app.Activity activity) {
			}

			@Override
			public void onActivitySaveInstanceState(android.app.Activity activity, android.os.Bundle outState) {
			}

			@Override
			public void onActivityDestroyed(android.app.Activity activity) {
				InAppToast.clear(activity);
			}
		});
	}

	public class MyUncaughtExceptionHandler implements Thread.UncaughtExceptionHandler {
		@Override
		public void uncaughtException(Thread thread, Throwable e) {

			String yingyongname = "应用名";
			String banbencode = "";
			String banbenname = "";
			try {
				android.content.pm.PackageManager pm = myapplication.this.getPackageManager();
				android.content.pm.PackageInfo pin = pm.getPackageInfo(myapplication.this.getPackageName(), 0);
				yingyongname = myapplication.this.getResources().getString(pin.applicationInfo.labelRes);
				banbencode = pin.versionCode + "";
				banbenname = pin.versionName;
			} catch (Exception e3) {
				LogDog.e("crash.readVersion", e3);
			}

			String s = "";
			try {
				Writer writer = new StringWriter();
				PrintWriter printWriter = new PrintWriter(writer);
				e.printStackTrace(printWriter);
				printWriter.flush();
				s = writer.toString();
			} catch (Exception e2) {
				LogDog.e("crash.stack", e2);
			}

			String cuowudaima1 = "[e.tostring]:" + e.toString() + "\n";

			String now;
			try {
				now = new java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).format(new java.util.Date());
			} catch (Exception e4) {
				LogDog.e("crash.time", e4);
				now = "";
			}
			String cuowurizhi = "   抱歉，程序崩溃了！您可以将错误代码反馈给我们，以便我们尽快解决此问题。您可以通过在下载页面的评论区留言或者给我们email:hman6@qq.com\n   《"
				+ yingyongname + "》错误代码:\nv" + banbenname + "(" + banbencode + ")in SDK:" + android.os.Build.VERSION.SDK_INT
				+ " t" + now + " thread:" + thread.getName() + "\n" + cuowudaima1 + "\n[e.printStackTrace]:" + s + "   ---it's all---";

			LogDog.e("CRASH thread:" + thread.getName(), e);
			LogDog.log(cuowurizhi);

			try {
				android.content.Intent intent = new android.content.Intent(getApplicationContext(), activitycuowu.class);
				intent.putExtra("maple", cuowurizhi);
				intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
				startActivity(intent);
			} catch (Exception e5) {
				LogDog.e("crash.startPage", e5);
			}
			if (thread.getName().toLowerCase().equals("main")) {
				System.exit(0);
			}
		}
	}
}