package dev.daan.hyperscale.hall;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Partial Image Compiler progress stored on an {@code empty_image_card}.
 * Successful calibration runs are written here so a failed later run does not wipe earlier matches.
 */
public record CalibrationProgress(
        int matched,
        int tickSum,
        long energySum,
        long patternEnergy,
        List<StackCount> inputs,
        List<StackCount> outputs,
        List<FluidStackCount> fluidInputs,
        List<FluidStackCount> fluidOutputs
) {
    public static final Codec<CalibrationProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("matched").forGetter(CalibrationProgress::matched),
            Codec.INT.fieldOf("tick_sum").forGetter(CalibrationProgress::tickSum),
            Codec.LONG.fieldOf("energy_sum").forGetter(CalibrationProgress::energySum),
            Codec.LONG.fieldOf("pattern_energy").forGetter(CalibrationProgress::patternEnergy),
            StackCount.CODEC.listOf().fieldOf("inputs").forGetter(CalibrationProgress::inputs),
            StackCount.CODEC.listOf().fieldOf("outputs").forGetter(CalibrationProgress::outputs),
            FluidStackCount.CODEC.listOf().optionalFieldOf("fluid_inputs", List.of()).forGetter(CalibrationProgress::fluidInputs),
            FluidStackCount.CODEC.listOf().optionalFieldOf("fluid_outputs", List.of()).forGetter(CalibrationProgress::fluidOutputs)
    ).apply(instance, CalibrationProgress::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, CalibrationProgress> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CalibrationProgress decode(RegistryFriendlyByteBuf buf) {
            int matched = ByteBufCodecs.VAR_INT.decode(buf);
            int tickSum = ByteBufCodecs.VAR_INT.decode(buf);
            long energySum = ByteBufCodecs.VAR_LONG.decode(buf);
            long patternEnergy = ByteBufCodecs.VAR_LONG.decode(buf);
            List<StackCount> inputs = ByteBufCodecs.collection(ArrayList::new, StackCount.STREAM_CODEC).decode(buf);
            List<StackCount> outputs = ByteBufCodecs.collection(ArrayList::new, StackCount.STREAM_CODEC).decode(buf);
            List<FluidStackCount> fluidInputs = ByteBufCodecs.collection(ArrayList::new, FluidStackCount.STREAM_CODEC).decode(buf);
            List<FluidStackCount> fluidOutputs = ByteBufCodecs.collection(ArrayList::new, FluidStackCount.STREAM_CODEC).decode(buf);
            return new CalibrationProgress(matched, tickSum, energySum, patternEnergy, inputs, outputs, fluidInputs, fluidOutputs);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, CalibrationProgress value) {
            ByteBufCodecs.VAR_INT.encode(buf, value.matched());
            ByteBufCodecs.VAR_INT.encode(buf, value.tickSum());
            ByteBufCodecs.VAR_LONG.encode(buf, value.energySum());
            ByteBufCodecs.VAR_LONG.encode(buf, value.patternEnergy());
            ByteBufCodecs.collection(ArrayList::new, StackCount.STREAM_CODEC).encode(buf, new ArrayList<>(value.inputs()));
            ByteBufCodecs.collection(ArrayList::new, StackCount.STREAM_CODEC).encode(buf, new ArrayList<>(value.outputs()));
            ByteBufCodecs.collection(ArrayList::new, FluidStackCount.STREAM_CODEC).encode(buf, new ArrayList<>(value.fluidInputs()));
            ByteBufCodecs.collection(ArrayList::new, FluidStackCount.STREAM_CODEC).encode(buf, new ArrayList<>(value.fluidOutputs()));
        }
    };

    public CalibrationProgress {
        matched = Math.max(0, matched);
        tickSum = Math.max(0, tickSum);
        energySum = Math.max(0L, energySum);
        inputs = inputs == null ? List.of() : List.copyOf(inputs);
        outputs = outputs == null ? List.of() : List.copyOf(outputs);
        fluidInputs = fluidInputs == null ? List.of() : List.copyOf(fluidInputs);
        fluidOutputs = fluidOutputs == null ? List.of() : List.copyOf(fluidOutputs);
    }

    public boolean hasPattern() {
        return this.matched > 0 && (!this.inputs.isEmpty() || !this.fluidInputs.isEmpty());
    }

    public Map<ResourceLocation, Integer> inputMap() {
        return toItemMap(this.inputs);
    }

    public Map<ResourceLocation, Integer> outputMap() {
        return toItemMap(this.outputs);
    }

    public Map<ResourceLocation, Integer> fluidInputMap() {
        return toFluidMap(this.fluidInputs);
    }

    public Map<ResourceLocation, Integer> fluidOutputMap() {
        return toFluidMap(this.fluidOutputs);
    }

    private static Map<ResourceLocation, Integer> toItemMap(List<StackCount> stacks) {
        Map<ResourceLocation, Integer> map = new HashMap<>();
        for (StackCount stack : stacks) {
            if (stack != null && stack.count() > 0) {
                map.merge(stack.item(), stack.count(), Integer::sum);
            }
        }
        return map;
    }

    private static Map<ResourceLocation, Integer> toFluidMap(List<FluidStackCount> stacks) {
        Map<ResourceLocation, Integer> map = new HashMap<>();
        for (FluidStackCount stack : stacks) {
            if (stack != null && stack.amount() > 0) {
                map.merge(stack.fluid(), stack.amount(), Integer::sum);
            }
        }
        return map;
    }
}
