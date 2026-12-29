// Modified from Ambient TV (Apache-2.0, see LICENSE-APACHE and NOTICE) by LivingRooomLabs in 2026.
// Changes Copyright 2026 LivingRooomLabs.
// SPDX-License-Identifier: AGPL-3.0-only AND Apache-2.0
package org.ambienttv.home

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.util.concurrent.Executors

/** Sign in, choose all photos or people, and set up the screensaver. Everything works with a TV remote. */
class SettingsActivity : Activity() {
 private val worker = Executors.newSingleThreadExecutor()
 private var phone: PhoneSignInServer? = null
 private var phoneAddress: String? = null
 private var phoneSignIn: (String,Boolean,String,String,String)->Boolean = { _,_,_,_,_ -> false }
 private var nasAddress: ()->Pair<String,Boolean> = { "" to false }
 private lateinit var status: TextView
 private lateinit var signIn: Button
 private lateinit var peopleBox: LinearLayout
 private lateinit var peopleSection: LinearLayout
 private var peopleLoading=false
 private var signingIn=false
 private fun dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
 private fun say(text: String) = runOnUiThread { if(!isDestroyed)status.text=text }

 private fun label(text: String, parent: LinearLayout, size: Float=16f, color: Int=CouchTheme.INK, face: Typeface=CouchTheme.sans(this)) = TextView(this).apply {
  this.text=text; textSize=size; setTextColor(color); typeface=face; setPadding(0,dp(4),0,dp(6)); parent.addView(this)
 }
 private fun heading(text: String, parent: LinearLayout) = label(text,parent,22f,face=CouchTheme.brand(this,700)).apply { setPadding(0,dp(18),0,dp(6)) }
 private fun note(text: String, parent: LinearLayout) = label(text,parent,14f,CouchTheme.MUTED)
 private fun button(text: String, parent: LinearLayout, primary: Boolean=false, action: ()->Unit) = Button(this).apply {
  this.text=text; textSize=17f; isAllCaps=false; typeface=CouchTheme.sans(this@SettingsActivity,600); minHeight=dp(52); stateListAnimator=null
  setTextColor(if(primary)CouchTheme.BG else CouchTheme.INK); background=CouchTheme.control(resources.displayMetrics.density,primary)
  parent.addView(this,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(5); bottomMargin=dp(5) })
  setOnClickListener { action() }
 }
 private fun <T: CompoundButton> choice(view: T, text: String, parent: LinearLayout, checked: Boolean, changed: (Boolean)->Unit): T = view.apply {
  this.text=text; textSize=17f; typeface=CouchTheme.sans(this@SettingsActivity,500); setTextColor(CouchTheme.INK); buttonTintList=CouchTheme.tint
  minHeight=dp(48); setPadding(dp(10),0,dp(12),0); background=CouchTheme.control(resources.displayMetrics.density); isSaveEnabled=false
  isChecked=checked; setOnCheckedChangeListener { _,value -> changed(value) }
  parent.addView(this,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4); bottomMargin=dp(4) })
 }
 private fun field(name: String, parent: LinearLayout, value: String="", secret: Boolean=false, uri: Boolean=false): EditText {
  label(name,parent,15f,CouchTheme.MUTED)
  return EditText(this).apply {
   contentDescription=name; setText(value); setSingleLine(true); isSaveEnabled=false; textSize=18f; setTextColor(CouchTheme.INK)
   setPadding(dp(14),dp(10),dp(14),dp(10)); minHeight=dp(52); background=CouchTheme.control(resources.displayMetrics.density)
   inputType=InputType.TYPE_CLASS_TEXT or when { secret -> InputType.TYPE_TEXT_VARIATION_PASSWORD; uri -> InputType.TYPE_TEXT_VARIATION_URI; else -> InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
   typeface=CouchTheme.sans(this@SettingsActivity,500)
   imeOptions=EditorInfo.IME_ACTION_NEXT or EditorInfo.IME_FLAG_NO_EXTRACT_UI
   parent.addView(this,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(4) })
  }
 }
 private fun column() = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
 private fun reload() {
  status.text="Loading random photos…"
  Photos.refresh(applicationContext,true,{ say(it) }) { say(it) }
 }

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  CouchTheme.protect(window)
  phone=PhoneSignInServer(::phonePage).also { phoneAddress=it.start() }
  build()
 }

 /** Lays out the screen from what is saved. Called again after the phone changes something. */
 private fun build() {
  window.statusBarColor=CouchTheme.BG; window.navigationBarColor=CouchTheme.BG
  val root = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(dp(48),dp(28),dp(48),0); setBackgroundColor(CouchTheme.BG) }
  setContentView(root)
  val intro = column().apply { setPadding(0,0,dp(32),0) }
  root.addView(intro,LinearLayout.LayoutParams(0,-1,0.38f))
  val content = column().apply { setPadding(dp(4),0,dp(4),dp(32)) }
  root.addView(ScrollView(this).apply { isFillViewport=true; isVerticalScrollBarEnabled=false; isFocusable=false; addView(content) },LinearLayout.LayoutParams(0,-1,0.62f))

  val name = LinearLayout(this).apply { gravity=Gravity.CENTER_VERTICAL; intro.addView(this) }
  name.addView(ImageView(this).apply { setImageResource(R.drawable.couch) },LinearLayout.LayoutParams(dp(56),dp(56)).apply { marginEnd=dp(12) })
  label("Couch Photos",name,28f,face=CouchTheme.brand(this,700))
  status = label(Photos.status(this),intro,17f).apply { setPadding(0,dp(14),0,dp(14)) }

  phoneAddress?.let { phoneSection(it,intro) }
  val signedIn = signedIn()
  val ready=!AppPreferences.demo(this)
  if(ready) { showSection(content); signInSection(content); folderSection(content) } else { signInSection(content); folderSection(content); showSection(content) }
  screensaverSection(content)
  if(ready && !built) { if(signedIn)loadPeople(); Photos.refresh(applicationContext,false,{ say(it) }) { say(it) } }
  built=true
 }
 private var built=false
 private fun signedIn()=Vault(this).read()!=null && !AppPreferences.demo(this)

 private fun phoneSection(address: String, intro: LinearLayout) {
  label("Use your phone",intro,18f,face=CouchTheme.brand(this,700))
  note("On the same Wi-Fi, scan this to sign in or change these settings.",intro)
  val code=PhoneAccess.qr(address)
  intro.addView(ImageView(this).apply { setImageBitmap(code); contentDescription="QR code for $address"; scaleType=ImageView.ScaleType.FIT_XY },LinearLayout.LayoutParams(dp(148),dp(148)).apply { topMargin=dp(4); bottomMargin=dp(4) })
  label(address,intro,16f,CouchTheme.COUCH,CouchTheme.sans(this,600))
  note("Not encrypted, and only while this screen is open.",intro)
 }

 /** Runs [work] on the screen's thread and waits for it; null if the screen is busy or gone. */
 private fun <T> onScreen(work: ()->T): T? {
  val task=java.util.concurrent.FutureTask(work)
  runOnUiThread(task)
  return try { task.get(5,java.util.concurrent.TimeUnit.SECONDS) } catch(_: Exception) { null }
 }

 /** Answers the phone. Runs on the phone server's threads. */
 private fun phonePage(place: String, form: List<Pair<String,String>>?): String {
  val root=phone?.root.orEmpty()
  if(place=="folder") {
   val saved=SharedFolder.details(this)
   if(form==null) return PhoneSignInPolicy.folder(root,"",saved?.first.orEmpty(),saved?.second.orEmpty(),saved!=null)
   val sent=form.toMap()
   val note=if(sent["remove"]!=null) { removeFolder(); "Shared folder removed." } else {
    val (said,kept)=SharedFolder.save(applicationContext,sent["a"].orEmpty(),sent["u"].orEmpty(),sent["p"].orEmpty())
    if(kept) folderChanged()
    said
   }
   val now=SharedFolder.details(this)
   return PhoneSignInPolicy.folder(root,note,now?.first ?: sent["a"].orEmpty(),now?.second ?: sent["u"].orEmpty(),now!=null)
  }
  if(place=="signin" || AppPreferences.demo(this)) {
   if(form==null) return (onScreen { nasAddress() } ?: ("" to false)).let { PhoneSignInPolicy.page("",it.first,it.second,root) }
   val sent=form.toMap(); val address=sent["a"].orEmpty().trim(); val http=sent["h"]!=null
   val fields=PhoneSignInPolicy.signIn(sent) ?: return PhoneSignInPolicy.page("Enter your username and password.",address,http,root)
   if(onScreen { phoneSignIn(address,http,fields.first,fields.second,fields.third) }!=true) return PhoneSignInPolicy.result("The TV is busy with an earlier sign-in. Try again in a moment.",root)
   val until=System.currentTimeMillis()+60000
   while(System.currentTimeMillis()<until) {
    try { Thread.sleep(300) } catch(_: InterruptedException) { break }
    onScreen { if(signingIn)null else status.text.toString() }?.let { return PhoneSignInPolicy.result(it,root) }
   }
   return PhoneSignInPolicy.result("Still working. Look at the TV in a moment.",root)
  }
  if(form==null) return PhoneAccess.page(this,root,"",onScreen { status.text.toString() }.orEmpty())
  return onScreen {
   val saved=PhoneAccess.save(this,form)
   build()
   if(saved.reload) reload()
   PhoneAccess.page(this,root,saved.note,status.text.toString())
  } ?: PhoneSignInPolicy.result("The TV did not answer. Check that Couch Photos is open.",root)
 }

 /** After the folder was saved or removed, on any thread: new photos, and a screen that offers what is now there. */
 private fun folderChanged() {
  AppPreferences.updateDemo(applicationContext)
  runOnUiThread { if(!isDestroyed) { build(); if(AppPreferences.demo(this))status.text=Photos.status(this) else reload() } }
 }
 private fun removeFolder() { SharedFolder.forget(applicationContext); folderChanged() }

 private fun folderSection(content: LinearLayout) {
  heading("Shared folder (optional)",content)
  note("Photos and videos from a folder shared by a PC or NAS on your home network. Folders inside it are included.",content)
  val saved=SharedFolder.details(this)
  val address=field("Folder address, such as \\\\192.168.1.20\\photos",content,saved?.first.orEmpty(),uri=true)
  val user=field("Folder username, blank if none is needed",content,saved?.second.orEmpty())
  val password=field("Folder password"+(if(saved!=null)", blank to keep the saved one" else ""),content,secret=true)
  val reply=label("",content,17f,CouchTheme.COUCH,CouchTheme.sans(this,600)).apply { visibility=View.GONE }
  var trying=false
  button("Save shared folder",content,!signedIn()) {
   if(trying)return@button
   trying=true; reply.visibility=View.VISIBLE; reply.text="Trying the folder…"
   val a=address.text.toString(); val u=user.text.toString(); val p=password.text.toString(); password.text.clear()
   worker.execute {
    val (said,kept)=SharedFolder.save(applicationContext,a,u,p)
    if(kept)folderChanged() else runOnUiThread { trying=false; reply.text=said }
   }
  }
  if(saved!=null) button("Remove shared folder",content) { removeFolder() }
 }

 private fun showSection(content: LinearLayout) {
  if(signedIn() && SharedFolder.has(this)) {
   heading("Where photos come from",content)
   val origins=RadioGroup(this).apply { content.addView(this,LinearLayout.LayoutParams(-1,-2)) }
   for(origin in PhotoOrigin.values()) choice(RadioButton(this),origin.label,origins,false) {}.apply { id=View.generateViewId(); tag=origin }
   origins.check(origins.findViewWithTag<View>(AppPreferences.origin(this)).id)
   origins.setOnCheckedChangeListener { group,id -> AppPreferences.setOrigin(this,group.findViewById<View>(id).tag as PhotoOrigin); reload() }
  }
  heading("What to show",content)
  // People and spaces belong to Synology Photos; a folder alone has neither.
  if(!signedIn() && SharedFolder.has(this)) { note("Everything in the shared folder, picked at random.",content); button("Shuffle new photos now",content,true) { reload() }; return }
  note("Photos are picked at random from everything you choose here.",content)
  val group = RadioGroup(this).apply { content.addView(this,LinearLayout.LayoutParams(-1,-2)) }
  val all = choice(RadioButton(this),"All photos",group,false) {}.apply { id=View.generateViewId() }
  val some = choice(RadioButton(this),"Only people I choose",group,false) {}.apply { id=View.generateViewId() }
  group.check(if(AppPreferences.showAll(this))all.id else some.id)
  peopleSection = column().apply { setPadding(dp(24),0,0,0); visibility=if(AppPreferences.showAll(this@SettingsActivity))View.GONE else View.VISIBLE; content.addView(this) }
  peopleBox = column().also { peopleSection.addView(it) }
  showPeople()
  button("Read the people list again",peopleSection) { loadPeople() }
  group.setOnCheckedChangeListener { _,id ->
   val everything = id==all.id
   AppPreferences.setShowAll(this,everything)
   peopleSection.visibility=if(everything)View.GONE else View.VISIBLE
   if(!everything && AppPreferences.knownPeople(this).isEmpty()) loadPeople()
   if(everything || AppPreferences.people(this).isNotEmpty()) reload() else status.text="Tick the people you want to see."
  }
  note("Look in",content)
  for(space in PhotoSpace.values()) choice(CheckBox(this),space.label,content,AppPreferences.useSpace(this,space)) { AppPreferences.setUseSpace(this,space,it); showPeople(); loadPeople(); reload() }
  button("Shuffle new photos now",content,true) { reload() }
 }

 private fun showPeople() {
  peopleBox.removeAllViews()
  val spaces=AppPreferences.spaces(this)
  val known=AppPreferences.knownPeople(this).filter { it.space in spaces }
  if(known.isEmpty()) { note(if(peopleLoading)"Reading names from your NAS…" else "No named people yet. Name faces under People in Synology Photos, then read the list again.",peopleBox); return }
  val chosen=PersonRef.resolve(AppPreferences.people(this),known).map { it.key }.toMutableSet()
  for(person in known.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })) {
   val detail=listOfNotNull(if(person.count>0)"${person.count} photos" else null,if(spaces.size>1)person.space.label else null).joinToString(", ")
   choice(CheckBox(this),person.name+(if(detail.isEmpty())"" else "  ·  $detail"),peopleBox,person.key in chosen) { ticked ->
    if(ticked)chosen.add(person.key) else chosen.remove(person.key)
    // People in a space that is switched off keep their tick for when it is switched on again.
    AppPreferences.savePeople(this,AppPreferences.people(this).filter { it.space !in spaces }+known.filter { it.key in chosen })
    if(chosen.isEmpty()) status.text="Tick at least one person, or choose All photos." else reload()
   }
  }
 }

 private fun loadPeople() {
  val session=Vault(this).read()
  if(session==null || AppPreferences.demo(this)) { status.text="Sign in to your NAS to see the people it knows."; return }
  if(peopleLoading || !::peopleBox.isInitialized)return
  peopleLoading=true
  if(AppPreferences.knownPeople(this).isEmpty())showPeople()
  worker.execute {
   var problem:String?=null
   val read=mutableListOf<PersonRef>();var answered=0
   for(space in PhotoSpace.values()) {
    try {
     read+=try { Synology(session.first,session.second).people(space) } catch(e: ApiFailure) {
      if(!SignInMemoryPolicy.ended(e.code))throw e
      // The photo load may just have renewed the session; otherwise renew it here.
      val latest=Vault(this).read()
      (if(latest!=null && latest.second!=session.second)Synology(latest.first,latest.second) else SavedSignIn.renew(applicationContext,session.first) ?: throw e).people(space)
     }
     answered++
    } catch(e: Exception) { if(e !is ApiFailure || SignInMemoryPolicy.ended(e.code))problem="Could not read the people list. "+(if(e is ApiFailure)"Sign in again." else "Check that the NAS is on.") }
   }
   runOnUiThread {
    peopleLoading=false
    if(isDestroyed)return@runOnUiThread
    val before=AppPreferences.knownPeople(this)
    if(answered>0 && problem==null && read!=before) AppPreferences.saveKnownPeople(this,read)
    // Rebuilding moves the remote's position, so only do it when something changed.
    if(read!=before || before.isEmpty()) showPeople()
    problem?.let { status.text=it }
   }
  }
 }

 private fun signInSection(content: LinearLayout) {
  heading("Synology sign-in",content)
  val saved=Vault(this).read()?.first
  val base = field("NAS address, such as http://192.168.1.20:5000 or http://synology:5000",content,saved ?: "",uri=true)
  val localConsent = choice(CheckBox(this),"Allow a local http:// address (not encrypted)",content,saved?.startsWith("http:")==true) {}
  val user = field("Username",content)
  val password = field("Password",content,secret=true)
  val otp = field("Verification code, only if you use one",content)
  val remember = choice(CheckBox(this),"Stay signed in on this TV",content,true) {}
  note("Keeps your username and password on this TV, encrypted, so photos keep changing after the NAS restarts.",content)
  // The same words as under the app's name, but beside the button that was just pressed.
  val reply=label("",content,17f,CouchTheme.COUCH,CouchTheme.sans(this,600)).apply { visibility=View.GONE }
  status.addTextChangedListener(object:android.text.TextWatcher {
   override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int) {}
   override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int) {}
   override fun afterTextChanged(s:android.text.Editable?) {
    if(reply.visibility!=View.VISIBLE)return
    reply.text=s?.toString().orEmpty()
    // A longer message pushes the button down; keep both in view.
    if(signIn.isFocused)signIn.post { signIn.requestRectangleOnScreen(android.graphics.Rect(0,0,signIn.width,signIn.height)) }
   }
  })
  signIn = button("Sign in",content,true) {
   if(signingIn)return@button
   reply.visibility=View.VISIBLE
   val address = try { Synology.validateBase(base.text.toString()) } catch(_: Exception) { status.text="That NAS address will not work. Use one like http://192.168.1.20:5000, http://synology:5000 or https://…"; return@button }
   if(address.startsWith("http:") && !localConsent.isChecked) { status.text="Tick the box to allow a local http:// address, or use https://."; return@button }
   val username = user.text.toString(); val pass = password.text.toString(); val code = otp.text.toString()
   password.text.clear(); otp.text.clear()
   if(username.isBlank() || pass.isEmpty()) { status.text="Enter your username and password."; return@button }
   signingIn=true; status.text="Signing in…"
   val keep=remember.isChecked
   worker.execute {
    try {
     val signed = Synology(address).signIn(username,pass,code,"",keep)
     Photos.stop()
     Photos.clear(applicationContext)
     AppPreferences.setDemo(applicationContext,false)
     Vault(this).save(address,signed.sid)
     if(keep)SavedSignIn.save(applicationContext,address,username,pass,signed.device)
     runOnUiThread { signingIn=false; if(!isDestroyed) {
      // With a shared folder alone, this screen had no people list and no choice of where photos come from.
      if(SharedFolder.has(this))build()
      status.text="Signed in. Loading random photos…"; loadPeople()
     }
      Photos.refresh(applicationContext,true,{ say(it) }) { say(it) } }
    } catch(e: ApiFailure) { runOnUiThread {
     status.text=when(e.code) { 403 -> "A verification code is needed. Enter the password and current code."
      404 -> "The verification code was rejected. Try the current one."
      400 -> "Username or password was rejected."
      402 -> "This account is not allowed to use Synology Photos."
      406 -> "This account must finish setting up sign-in verification on the NAS first."
      407 -> "The NAS has blocked this TV's address after failed sign-ins. Unblock it in DSM."
      else -> "Sign-in was refused (code ${e.code})." }; signingIn=false
    } } catch(_: IllegalArgumentException) { runOnUiThread { status.text="Photos are still loading. Try again in a moment."; signingIn=false }
    } catch(_: Exception) { runOnUiThread { status.text="Could not connect. Check the NAS address and, for https://, its certificate."; signingIn=false } }
   }
  }
  // A phone on the same network can send the sign-in instead: typing with a remote is slow.
  phoneSignIn={a,http,u,p,o->
   if(signingIn)false else {base.setText(a);localConsent.isChecked=http;user.setText(u);password.setText(p);otp.setText(o);signIn.performClick();true}
  }
  nasAddress={base.text.toString() to localConsent.isChecked}
  button("Sign out and erase stored photos",content) {
   val session=Vault(this).read()
   try { Photos.clear(this) } catch(_: IllegalArgumentException) { status.text="Photos are still loading. Try again in a moment."; return@button }
   SavedSignIn.clear(this); AppPreferences.savePeople(this,emptyList()); AppPreferences.saveKnownPeople(this,emptyList()); AppPreferences.setShowAll(this,true); AppPreferences.updateDemo(this)
   if(session!=null) worker.execute { try { Synology(session.first,session.second).call("SYNO.API.Auth","logout",mapOf("session" to "SynologyPhotos"),6) } catch(_: Exception) {} }
   build()
   if(!AppPreferences.demo(this))reload()
  }
 }

 private fun screensaverSection(content: LinearLayout) {
  heading("Screensaver",content)
  button("Choose Couch Photos as the TV's screensaver",content) {
   val opened=listOf(android.provider.Settings.ACTION_DREAM_SETTINGS,android.provider.Settings.ACTION_DISPLAY_SETTINGS,android.provider.Settings.ACTION_SETTINGS).any { try { startActivity(android.content.Intent(it)); true } catch(_: Exception) { false } }
   if(!opened) status.text="Open the TV's Settings and look for Screen saver."
  }
  button("Photos, videos and timing",content) { startActivity(android.content.Intent(this,DreamSettingsActivity::class.java)) }
  choice(CheckBox(this),"Dim in the evening (9 PM to 7 AM)",content,AppPreferences.dimEvening(this)) { AppPreferences.setDimEvening(this,it) }
  val earliest=field("Only photos taken on or after (YYYY-MM-DD). Leave blank for every year",content,AppPreferences.earliestPhotoDay(this))
  button("Save date",content) {
   try { AppPreferences.saveEarliestPhotoDay(this,earliest.text.toString()) } catch(_: IllegalArgumentException) { status.text="Enter the date like 2024-01-31, or leave it blank."; return@button }
   if(AppPreferences.demo(this))status.text="Date saved." else reload()
  }
  heading("Weather (optional)",content)
  val weatherOn=choice(CheckBox(this),"Show the weather",content,AppPreferences.weatherEnabled(this)) {}
  val place=field("Place name",content,AppPreferences.saved(this,"weatherLabel"))
  val latitude=field("Latitude",content,AppPreferences.saved(this,"latitude"))
  val longitude=field("Longitude",content,AppPreferences.saved(this,"longitude"))
  button("Save weather",content) {
   try { AppPreferences.saveWeather(this,weatherOn.isChecked,place.text.toString(),latitude.text.toString(),longitude.text.toString()); WeatherStore.clear(this); WeatherStore.refresh(applicationContext); status.text="Weather saved." }
   catch(_: IllegalArgumentException) { status.text="Enter a short place name, latitude from -90 to 90 and longitude from -180 to 180." }
  }
  note("When on, these coordinates are sent to Open-Meteo. Weather data: open-meteo.com, CC BY 4.0.",content)
  heading("Projectivy",content)
  note("Couch Photos can also be Projectivy's wallpaper: choose it in Projectivy's wallpaper settings. Projectivy stays your home screen.",content)
  heading("About",content)
  button("Licenses",content) { startActivity(android.content.Intent(this,LicensesActivity::class.java)) }
 }
 override fun onStart() {
  super.onStart()
  // The phone's page works only while this screen is open; its address normally stays the same when it returns.
  val address=phone?.start()
  if(address!=phoneAddress) { phoneAddress=address; build() }
 }
 override fun onStop() { phone?.stop(); super.onStop() }
 override fun onDestroy() { phone?.stop(); phone=null; worker.shutdown(); super.onDestroy() }
}
