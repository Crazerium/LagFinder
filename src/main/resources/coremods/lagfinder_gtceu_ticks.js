function initializeCoreMod() {
    var Opcodes = Java.type('org.objectweb.asm.Opcodes');
    var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
    var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
    var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');

    var hook = 'lagfinder/compat/GtTickOwner';
    var supplier = 'Ljava/util/function/BooleanSupplier;';
    var runnable = 'Ljava/lang/Runnable;';
    var blockEntity = 'Lnet/minecraft/world/level/block/entity/BlockEntity;';
    var subscription = 'Lcom/gregtechceu/gtceu/api/machine/TickableSubscription;';

    return {
        'lagfinder_gtceu_owner': {
            'target': {
                'type': 'CLASS',
                'name': 'com.gregtechceu.gtceu.api.blockentity.GTBlockEntity'
            },
            'transformer': function (target) {
                for (var i = 0; i < target.methods.size(); i++) {
                    var method = target.methods.get(i);
                    if (method.name !== '<init>') continue;
                    var instructions = method.instructions.toArray();
                    for (var j = 0; j < instructions.length; j++) {
                        var field = instructions[j];
                        if (field.getOpcode() !== Opcodes.PUTFIELD || field.owner !== target.name
                            || field.name !== 'isRemove' || field.desc !== supplier) continue;
                        var code = new InsnList();
                        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, hook, 'withOwner',
                            '(' + supplier + blockEntity + ')' + supplier, false));
                        method.instructions.insertBefore(field, code);
                        method.maxStack = Math.max(method.maxStack, 3);
                    }
                }
                return target;
            }
        },
        'lagfinder_gtceu_tick': {
            'target': {
                'type': 'CLASS',
                'name': 'com.gregtechceu.gtceu.utils.TaskHandler'
            },
            'transformer': function (target) {
                for (var i = 0; i < target.methods.size(); i++) {
                    var method = target.methods.get(i);
                    if (method.name !== 'enqueueTick' || method.desc !== '(' + supplier + runnable + 'II)' + subscription
                        || (method.access & Opcodes.ACC_STATIC) !== 0) continue;
                    var code = new InsnList();
                    code.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    code.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, hook, 'withTiming',
                        '(' + supplier + runnable + ')' + runnable, false));
                    code.add(new VarInsnNode(Opcodes.ASTORE, 2));
                    method.instructions.insert(code);
                    method.maxStack = Math.max(method.maxStack, 2);
                }
                return target;
            }
        }
    };
}
