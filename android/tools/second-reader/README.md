# Second reader

Trains the small model (`feature/nlp/src/main/resources/second-reader.bin`) that reads chat messages next to the rules in `VietnameseTextParser`.
It only needs to be run again when there are new labelled messages. Needs a GPU, PyTorch and Transformers.

1. Write messages in the format explained at the top of `feature/nlp/src/test/resources/messages-dev.txt`.
2. Export them as the model sees them (paths separated by `:`):
   `DEBTFLOW_EXPORT=a.txt:b.txt DEBTFLOW_EXPORT_TO=data.jsonl ./gradlew :feature:nlp:test --tests '*ExportForTraining' --rerun`
3. `python train.py data.jsonl --save model.pt` (add `--hold SET` or `--fold N` to keep messages out and see how it does on them)
4. `python export.py model.pt ../../feature/nlp/src/main/resources/second-reader.bin`
5. Mark both readers together on messages neither has seen: `DEBTFLOW_MESSAGES=new.txt ./gradlew :feature:nlp:test --tests '*readsRealMessages' --rerun -i`

Starts from the first layers of [intfloat/multilingual-e5-small](https://huggingface.co/intfloat/multilingual-e5-small) (MIT licence).
`compose()` in `check.py` is a shorter version of `opinion()` in `SecondOpinion.kt`, so the marks in training come out a little lower than the app's; step 5 is the one that counts.
