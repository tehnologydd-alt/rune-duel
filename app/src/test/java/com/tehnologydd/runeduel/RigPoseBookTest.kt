package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class RigPoseBookTest {
    private val arm="guardian/arm_01"
    private val wrist="guardian/arm_01_hand"
    private val tip="guardian/hammer_tip"
    private val base=mapOf(arm to RigAdjustment(angle=10f),tip to RigAdjustment(dx=6f,locked=true))
    private val keys=listOf(arm,wrist,tip)

    @Test fun editingAttackDoesNotOverwriteIdleOrGuard(){
        val idle=RigPoseBook(base).saveFrame("guardian",RigAction.IDLE,0f,keys,base+(arm to RigAdjustment(angle=25f)))
        val attack=RigPoseBook(idle).saveFrame("guardian",RigAction.ATTACK,.5f,keys,base+(arm to RigAdjustment(angle=75f)))
        val guard=RigPoseBook(attack).saveFrame("guardian",RigAction.GUARD,.3f,keys,base+(arm to RigAdjustment(angle=-35f)))
        val book=RigPoseBook(guard)
        assertEquals(25f,book.resolve("guardian",RigAction.IDLE,0f).getValue(arm).angle,.001f)
        assertEquals(75f,book.resolve("guardian",RigAction.ATTACK,.5f).getValue(arm).angle,.001f)
        assertEquals(-35f,book.resolve("guardian",RigAction.GUARD,.3f).getValue(arm).angle,.001f)
        assertEquals(10f,book.base.getValue(arm).angle,.001f)
    }
    @Test fun twoKeyframesInterpolateAndReturnToIdle(){
        val idle=RigPoseBook(base).saveFrame("guardian",RigAction.IDLE,0f,keys,base+(arm to RigAdjustment(angle=20f)))
        val first=RigPoseBook(idle).saveFrame("guardian",RigAction.ATTACK,.25f,keys,base+(arm to RigAdjustment(angle=40f)))
        val second=RigPoseBook(first).saveFrame("guardian",RigAction.ATTACK,.75f,keys,base+(arm to RigAdjustment(angle=80f)))
        val book=RigPoseBook(second)
        assertEquals(listOf(25,75),book.frames("guardian",RigAction.ATTACK))
        assertEquals(60f,book.resolve("guardian",RigAction.ATTACK,.5f).getValue(arm).angle,.001f)
        assertEquals(20f,book.resolve("guardian",RigAction.ATTACK,1f).getValue(arm).angle,.001f)
    }
    @Test fun weaponOffsetsAndLocksRemainShared(){
        val saved=RigPoseBook(base).saveFrame("guardian",RigAction.ATTACK,.5f,keys,base+(tip to RigAdjustment(dx=50f)))
        assertEquals(base.getValue(tip),RigPoseBook(saved).resolve("guardian",RigAction.ATTACK,.5f).getValue(tip))
        val moved=saved+(tip to RigAdjustment(dx=12f,locked=true))
        for(action in RigAction.entries)assertEquals(moved.getValue(tip),RigPoseBook(moved).resolve("guardian",action,.5f).getValue(tip))
    }
    @Test fun charactersAreIndependentAndResetOnlyAffectsSelectedFrame(){
        val first=RigPoseBook(base).saveFrame("guardian",RigAction.ATTACK,.5f,keys,base+(arm to RigAdjustment(angle=70f)))
        val mage="mage/grip_hand_basic"
        val all=RigPoseBook(first).saveFrame("mage",RigAction.ATTACK,.5f,listOf(mage),mapOf(mage to RigAdjustment(angle=45f)))
        val reset=RigPoseBook(all).resetFrame("guardian",RigAction.ATTACK,.5f)
        val book=RigPoseBook(reset)
        assertTrue(book.frames("guardian",RigAction.ATTACK).isEmpty())
        assertEquals(45f,book.resolve("mage",RigAction.ATTACK,.5f).getValue(mage).angle,.001f)
        assertEquals(base,book.base)
    }
}
