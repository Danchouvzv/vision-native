package com.visionnative.glasses

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.test.InstrumentationTestCase
import com.visionnative.glasses.math.LearningSubject
import com.visionnative.glasses.model.Photo
import com.visionnative.glasses.voice.*
import java.io.File
import java.util.UUID

/** Real app-private storage/manifest checks, isolated from the user's actual session. No mic test claim. */
@Suppress("DEPRECATION")
class ConversationStorageTest:InstrumentationTestCase() {
    private lateinit var directory:File
    private lateinit var isolated:Context
    override fun setUp(){
        super.setUp();directory=File(instrumentation.targetContext.cacheDir,"conversation-test-${UUID.randomUUID()}").apply{mkdirs()}
        isolated=object:ContextWrapper(instrumentation.targetContext){override fun getNoBackupFilesDir()=directory;override fun getCacheDir()=directory}
    }
    override fun tearDown(){directory.deleteRecursively();super.tearDown()}
    private fun fixture():ConversationSession{
        val id=UUID.randomUUID().toString()
        return ConversationRules.create(LearningSubject.GENERAL,listOf(Photo(id,"$id.jpg","$id.thumb.jpg",320,240,100)),"Original answer fixture","gpt-6.2-sol",null)
    }
    fun testConversationSurvivesNewStoreInstance(){val c=fixture();ConversationStore(isolated).save(c);assertEquals(c,ConversationStore(isolated).load())}
    fun testInvalidReplacementPreservesExistingConversation(){val c=fixture();val store=ConversationStore(isolated);store.save(c);assertTrue(runCatching{store.save(c.copy(version=2))}.isFailure);assertEquals(c,ConversationStore(isolated).load())}
    fun testDeleteConversationDoesNotDeletePhotoOrCredentialFixture(){val photo=File(directory,"preserved.jpg").apply{writeBytes(byteArrayOf(1,2))};val key=File(directory,"key-fixture.bin").apply{writeBytes(byteArrayOf(3,4))};ConversationStore(isolated).apply{save(fixture());delete()};assertNull(ConversationStore(isolated).load());assertTrue(photo.exists()&&key.exists())}
    fun testTemporaryWaveCleanupIsSeparateFromPhotos(){val temp=WaveRecorder.directory(isolated);File(temp,"question.wav").writeBytes(WaveFormat.header(16000,2)+byteArrayOf(1,0));val photo=File(temp,"preserved.jpg").apply{writeBytes(byteArrayOf(1))};WaveRecorder.cleanup(isolated);assertFalse(File(temp,"question.wav").exists());assertTrue(photo.exists())}
    fun testRecordAudioPermissionDeclaredAndMicrophoneOptional(){val pm=instrumentation.targetContext.packageManager;val pkg=pm.getPackageInfo(instrumentation.targetContext.packageName,PackageManager.GET_PERMISSIONS or PackageManager.GET_CONFIGURATIONS);assertTrue(pkg.requestedPermissions.contains(Manifest.permission.RECORD_AUDIO));val feature=pkg.reqFeatures.first{it.name==PackageManager.FEATURE_MICROPHONE};assertEquals(0,feature.flags and android.content.pm.FeatureInfo.FLAG_REQUIRED)}
}
