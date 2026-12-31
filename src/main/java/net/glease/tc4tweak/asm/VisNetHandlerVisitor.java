package net.glease.tc4tweak.asm;

import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;

import static net.glease.tc4tweak.asm.ASMConstants.ASMCALLHOOKSERVER_INTERNAL_NAME;
import static net.glease.tc4tweak.asm.TC4Transformer.log;
import static org.objectweb.asm.Opcodes.*;

class VisNetHandlerVisitor extends ClassVisitor {
    private static final String GET_ALL_CHILDREN_DESC = "(Lthaumcraft/api/visnet/TileVisNode;Ljava/util/ArrayList;)Ljava/util/ArrayList;";
    private String name;

    public VisNetHandlerVisitor(int api, ClassVisitor cv) {
        super(api, cv);
    }

    @Override
    public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
        this.name = name;
        super.visit(version, access, name, signature, superName, interfaces);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
        MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
        if ("getAllChildren".equals(name) && GET_ALL_CHILDREN_DESC.equals(desc)) {
            log.debug("Visiting {}{}", name, desc);
            return new GetAllChildrenVisitor(api, mv, this.name);
        }
        if ("canNodeBeSeen".equals(name) || "findClosestNodes".equals(name) || "calculateNearbyNodes".equals(name)) {
            ASMUtils.writeOverwrite(ASMCALLHOOKSERVER_INTERNAL_NAME, name, mv, null, desc);
            return null;
        }
        return mv;
    }

    private static class GetAllChildrenVisitor extends MethodVisitor {
        private final String className;

        public GetAllChildrenVisitor(int api, MethodVisitor mv, String className) {
            super(api, mv);
            this.className = className;
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
            if (opcode == INVOKESTATIC && className.equals(owner) && "getAllChildren".equals(name)
                    && GET_ALL_CHILDREN_DESC.equals(desc)) {
                mv.visitVarInsn(ALOAD, 0);
                ASMUtils.writeRedirect(mv, ASMCALLHOOKSERVER_INTERNAL_NAME, "getAllChildren", null, name, desc,
                        Type.getArgumentTypes(desc)[0]);
            } else {
                super.visitMethodInsn(opcode, owner, name, desc, itf);
            }
        }
    }
}
