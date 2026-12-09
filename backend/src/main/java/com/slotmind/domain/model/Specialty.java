package com.slotmind.domain.model;

/**
 * The clinician's specialty (Addendum A: GENERAL, SPECIALIST, PEDIATRIC).
 *
 * <p>Specialty is what makes a re-schedule legitimate when the patient's own clinician is unavailable
 * (AC-ENG-03): a GENERAL appointment may move to another GENERAL clinician, and the PEDIATRIC-only case
 * is what produces the no-option escalation (D-5).
 */
public enum Specialty {

    GENERAL,
    SPECIALIST,
    PEDIATRIC
}
