# Third-party notices

The code in this repository is under the MIT license (see [LICENSE](LICENSE)). The parts below
come from, or are written after, other projects and keep their own licenses.

## Fonts

[Inter](https://github.com/rsms/inter) and [PT Serif](https://www.paratype.com/fonts/pt/pt-serif)
(`app/src/main/res/font/`) are under the SIL Open Font License 1.1. The full texts ship with the app
in `app/src/main/assets/licenses/`.

## OpenCV

`colorization/stages/CLAHE.kt` is written after OpenCV's
[`clahe.cpp`](https://github.com/opencv/opencv/blob/4.x/modules/imgproc/src/clahe.cpp), whose
license follows. The same text ships with the app in `app/src/main/assets/licenses/opencv_clahe.txt`.

```
Copyright (C) 2013, NVIDIA Corporation, all rights reserved.
Copyright (C) 2014, Itseez Inc., all rights reserved.
Third party copyrights are property of their respective owners.

Redistribution and use in source and binary forms, with or without modification,
are permitted provided that the following conditions are met:

  * Redistribution's of source code must retain the above copyright notice,
    this list of conditions and the following disclaimer.

  * Redistribution's in binary form must reproduce the above copyright notice,
    this list of conditions and the following disclaimer in the documentation
    and/or other materials provided with the distribution.

  * The name of the copyright holders may not be used to endorse or promote products
    derived from this software without specific prior written permission.

This software is provided by the copyright holders and contributors "as is" and
any express or implied warranties, including, but not limited to, the implied
warranties of merchantability and fitness for a particular purpose are disclaimed.
In no event shall the copyright holders or contributors be liable for any direct,
indirect, incidental, special, exemplary, or consequential damages
(including, but not limited to, procurement of substitute goods or services;
loss of use, data, or profits; or business interruption) however caused
and on any theory of liability, whether in contract, strict liability,
or tort (including negligence or otherwise) arising in any way out of
the use of this software, even if advised of the possibility of such damage.
```

## Colorization models

The model weights are not in this repository: the app downloads them on demand.

- [DDColor](https://github.com/piddnad/DDColor): Apache License 2.0.
- [ECCV16](https://github.com/richzhang/colorization) (Zhang, Isola, Efros): the license below.
  The ECCV16 resizing around inference in `colorization/models/Models.kt` follows its `util.py`.

```
Copyright (c) 2016, Richard Zhang, Phillip Isola, Alexei A. Efros
All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are met:

* Redistributions of source code must retain the above copyright notice, this
  list of conditions and the following disclaimer.

* Redistributions in binary form must reproduce the above copyright notice,
  this list of conditions and the following disclaimer in the documentation
  and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

## Photos

Photos in the screenshots and test fixtures come from [PastVu](https://pastvu.com) and are subject
to [PastVu's rules](https://docs.pastvu.com/en/rules), not to the MIT license.

## Libraries

Libraries pulled in by Gradle (AndroidX, Google Play services, Coil, OkHttp, ONNX Runtime and
others) are not included in this repository and are under their own licenses.
