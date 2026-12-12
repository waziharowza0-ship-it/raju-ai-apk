RAJU AI APK মোবাইল দিয়ে তৈরি করার সহজ পদ্ধতি

এই প্যাকেজে Android project ZIP এবং GitHub Actions build workflow আছে। APK GitHub-এর cloud computer-এ build হবে; আপনার কম্পিউটার লাগবে না।

ধাপ ১: https://github.com খুলে account তৈরি/লগইন করুন।
ধাপ ২: New repository চাপুন। নাম দিন raju-ai-apk এবং Public নির্বাচন করুন (সহজে Actions ব্যবহার করার জন্য), তারপর Create repository।
ধাপ ৩: Add file > Upload files চাপুন। এই প্যাকেজ Extract করে ভেতরের দুটি জিনিস upload করুন:
  - RAJU_AI_English_Tutor_AI_Starter_v3.zip
  - .github ফোল্ডারটি (এর ভেতরে workflows/build-apk.yml আছে)
GitHub-এর মোবাইল ওয়েবসাইটে folder upload সমর্থিত না হলে আগে repository-তে .github/workflows/build-apk.yml ফাইলটি Create new file দিয়ে তৈরি করুন, তারপর RAJU_AI_English_Tutor_AI_Starter_v3.zip upload করুন।
ধাপ ৪: Commit changes চাপুন।
ধাপ ৫: Actions tab > Build RAJU AI APK > Run workflow > Run workflow চাপুন।
ধাপ ৬: Build শেষ হলে সবুজ Success দেখাবে। সেই run খুলে নিচে Artifacts থেকে RAJU-AI-debug-APK ডাউনলোড করুন। ZIP extract করে app-debug.apk-এ চাপুন এবং Install করুন। Android চাইলে এই উৎস থেকে Install অনুমতি দিন।

গুরুত্বপূর্ণ:
- এই workflow APK-র debug build তৈরি করে; Play Store release/signing নয়।
- এই APK build হলেও AI backend এখনো deploy করা হয়নি। তাই অনলাইন AI কথোপকথন চালু হবে না যতক্ষণ backend deploy করে MainActivity.kt-তে API_BASE_URL-এ HTTPS URL বসিয়ে আবার build করা না হয়।
- OpenAI API key কখনো Android app বা GitHub repository-তে দেবেন না; শুধু backend hosting-এর secret/environment variable-এ রাখবেন।
- APK install করতে Android-এর “Install unknown apps” অনুমতি লাগতে পারে।
