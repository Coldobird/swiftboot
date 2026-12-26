package dev.swiftboot.agent;

import org.objectweb.asm.tree.ClassNode;

interface Patch {
    /** Returns whether the expected code was found. If not, the class must be left untouched. */
    boolean apply(ClassNode node);
}
